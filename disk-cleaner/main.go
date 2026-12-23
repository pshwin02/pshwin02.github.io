// 용량 정리: 내 컴퓨터에서 지워도 되는 파일을 기준에 따라 찾아 주고, 고른 것만 지워요.
// 화면은 이 프로그램이 내 컴퓨터 안에서만 여는 웹 페이지예요. 밖으로는 아무것도 보내지 않아요.
package main

import (
	"crypto/rand"
	_ "embed"
	"encoding/hex"
	"encoding/json"
	"flag"
	"fmt"
	"io/fs"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"time"
)

//go:embed ui.html
var uiHTML string

type app struct {
	mu       sync.Mutex
	token    string
	host     string
	places   Places
	scanning bool
	stop     bool
	phase    string
	files    int64
	result   *Result
	allowed  map[string]string // 지워도 되는 경로 → 지우는 방식. 검사에서 나온 것만 지울 수 있어요.
	groups   map[string]int    // 중복 파일 경로 → 묶음 번호
	groupN   map[int]int       // 묶음 번호 → 남아 있는 개수
	lastPing time.Time
}

func (a *app) index(res *Result) {
	a.result = res
	a.allowed = map[string]string{}
	a.groups = map[string]int{}
	a.groupN = map[int]int{}
	for _, c := range res.Categories {
		for _, it := range c.Items {
			// 같은 파일이 여러 분류에 있으면 처음 방식(휴지통)을 유지해요.
			if _, ok := a.allowed[it.Path]; !ok {
				a.allowed[it.Path] = c.Mode
			}
			if c.ID == "dup" {
				a.groups[it.Path] = it.Group
				a.groupN[it.Group]++
			}
		}
	}
}

func (a *app) startScan(r Rules) bool {
	a.mu.Lock()
	if a.scanning {
		a.mu.Unlock()
		return false
	}
	a.scanning, a.stop, a.phase, a.files = true, false, "시작하고 있어요", 0
	a.mu.Unlock()
	go func() {
		res := scan(a.places, r, time.Now(),
			func() bool { a.mu.Lock(); defer a.mu.Unlock(); return a.stop },
			func(phase string, n int64) { a.mu.Lock(); a.phase, a.files = phase, n; a.mu.Unlock() })
		a.mu.Lock()
		a.index(&res)
		a.scanning = false
		a.mu.Unlock()
	}()
	return true
}

type deleteReply struct {
	Freed   int64    `json:"freed"`
	Deleted int      `json:"deleted"`
	Skipped []string `json:"skipped"`
	Error   string   `json:"error,omitempty"`
}

// remove 는 검사에서 나온 경로만 지워요. 화면이 엉뚱한 경로를 보내도 지우지 않아요.
func (a *app) remove(paths []string) deleteReply {
	a.mu.Lock()
	defer a.mu.Unlock()
	rep := deleteReply{Skipped: []string{}}
	if a.result == nil || a.scanning {
		rep.Error = "먼저 검사를 해 주세요"
		return rep
	}
	seen := map[string]bool{}
	take := map[int]int{}
	var list []string
	for _, p := range paths {
		if seen[p] {
			continue
		}
		seen[p] = true
		if _, ok := a.allowed[p]; !ok {
			rep.Error = "검사 결과에 없는 파일은 지우지 않아요"
			return rep
		}
		if g, ok := a.groups[p]; ok {
			take[g]++
		}
		list = append(list, p)
	}
	for g, n := range take {
		if n >= a.groupN[g] {
			rep.Error = "같은 파일 묶음에서는 하나를 꼭 남겨야 해요"
			return rep
		}
	}
	var bin []string
	sizes := map[string]int64{}
	for _, p := range list {
		switch a.allowed[p] {
		case "recycle":
			if st, err := os.Lstat(p); err == nil && st.Mode().IsRegular() {
				sizes[p] = st.Size()
				bin = append(bin, p)
			} else {
				rep.Skipped = append(rep.Skipped, p)
			}
		case "temp":
			st, err := os.Lstat(p)
			if err == nil && st.Mode().IsRegular() && os.Remove(p) == nil {
				rep.Freed += st.Size()
				rep.Deleted++
				delete(a.allowed, p)
			} else {
				rep.Skipped = append(rep.Skipped, p)
			}
		case "cache":
			var freed int64
			left := false
			filepath.WalkDir(p, func(q string, d fs.DirEntry, err error) error {
				if err != nil || d.IsDir() || !d.Type().IsRegular() {
					return nil
				}
				if i, e := d.Info(); e == nil && os.Remove(q) == nil {
					freed += i.Size()
				} else {
					left = true
				}
				return nil
			})
			rep.Freed += freed
			rep.Deleted++
			if left {
				rep.Skipped = append(rep.Skipped, p)
			}
			delete(a.allowed, p)
		}
	}
	if len(bin) > 0 {
		recycle(bin)
		for _, p := range bin {
			if _, err := os.Lstat(p); os.IsNotExist(err) {
				rep.Freed += sizes[p]
				rep.Deleted++
				delete(a.allowed, p)
				if g, ok := a.groups[p]; ok {
					a.groupN[g]--
					delete(a.groups, p)
				}
			} else {
				rep.Skipped = append(rep.Skipped, p)
			}
		}
	}
	// 묶음에 하나만 남았으면, 그 마지막 하나는 "같은 파일"이라는 이유로는 더 지울 수 없게 해요.
	elsewhere := map[string]bool{}
	for _, c := range a.result.Categories {
		if c.ID != "dup" {
			for _, it := range c.Items {
				elsewhere[it.Path] = true
			}
		}
	}
	for p, g := range a.groups {
		if a.groupN[g] < 2 && !elsewhere[p] {
			delete(a.allowed, p)
		}
	}
	// 화면에 보여 줄 결과에서도 지운 것을 빼요.
	for ci := range a.result.Categories {
		c := &a.result.Categories[ci]
		kept := c.Items[:0]
		for _, it := range c.Items {
			// 하나만 남은 묶음은 더는 "같은 파일"이 아니니 목록에서 빼요.
			if c.ID == "dup" && a.groupN[it.Group] < 2 {
				delete(a.groups, it.Path)
				c.Total -= it.Size
				c.Count--
				continue
			}
			if _, ok := a.allowed[it.Path]; ok {
				kept = append(kept, it)
			} else {
				c.Total -= it.Size
				c.Count--
			}
		}
		c.Items = kept
	}
	return rep
}

func (a *app) handler() http.Handler {
	mux := http.NewServeMux()
	reply := func(w http.ResponseWriter, v any) {
		w.Header().Set("Content-Type", "application/json; charset=utf-8")
		json.NewEncoder(w).Encode(v)
	}
	mux.HandleFunc("/", func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path != "/" || r.URL.Query().Get("t") != a.token {
			http.Error(w, "이 창은 용량 정리 프로그램에서만 열 수 있어요", http.StatusForbidden)
			return
		}
		w.Header().Set("Content-Type", "text/html; charset=utf-8")
		w.Header().Set("Cache-Control", "no-store")
		fmt.Fprint(w, strings.Replace(uiHTML, "__TOKEN__", a.token, 1))
	})
	api := func(path string, fn func(w http.ResponseWriter, r *http.Request)) {
		mux.HandleFunc("/api/"+path, func(w http.ResponseWriter, r *http.Request) {
			// 다른 웹 페이지가 몰래 이 프로그램에 "지워"라고 시키지 못하게 막아요.
			if r.Host != a.host || r.Header.Get("X-Token") != a.token {
				http.Error(w, "forbidden", http.StatusForbidden)
				return
			}
			a.mu.Lock()
			a.lastPing = time.Now()
			a.mu.Unlock()
			fn(w, r)
		})
	}
	api("overview", func(w http.ResponseWriter, r *http.Request) {
		size, count := binInfo()
		reply(w, map[string]any{"drives": drives(), "binSize": size, "binCount": count,
			"home": a.places.Home, "rules": defaultRules()})
	})
	api("scan", func(w http.ResponseWriter, r *http.Request) {
		rules := defaultRules()
		json.NewDecoder(r.Body).Decode(&rules)
		reply(w, map[string]any{"started": a.startScan(rules)})
	})
	api("cancel", func(w http.ResponseWriter, r *http.Request) {
		a.mu.Lock()
		a.stop = true
		a.mu.Unlock()
		reply(w, map[string]any{"ok": true})
	})
	api("status", func(w http.ResponseWriter, r *http.Request) {
		a.mu.Lock()
		defer a.mu.Unlock()
		out := map[string]any{"scanning": a.scanning, "phase": a.phase, "files": a.files}
		if !a.scanning && a.result != nil {
			out["result"] = a.result
		}
		reply(w, out)
	})
	api("delete", func(w http.ResponseWriter, r *http.Request) {
		var in struct {
			Paths []string `json:"paths"`
		}
		if r.Method != http.MethodPost || json.NewDecoder(r.Body).Decode(&in) != nil {
			http.Error(w, "bad request", http.StatusBadRequest)
			return
		}
		reply(w, a.remove(in.Paths))
	})
	api("emptybin", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			http.Error(w, "bad request", http.StatusBadRequest)
			return
		}
		before, _ := binInfo()
		emptyBin()
		after, _ := binInfo()
		reply(w, map[string]any{"freed": before - after})
	})
	api("reveal", func(w http.ResponseWriter, r *http.Request) {
		var in struct {
			Path string `json:"path"`
		}
		json.NewDecoder(r.Body).Decode(&in)
		a.mu.Lock()
		_, ok := a.allowed[in.Path]
		if !ok && a.result != nil {
			for _, f := range a.result.Folders {
				ok = ok || f.Path == in.Path
			}
		}
		a.mu.Unlock()
		if ok {
			reveal(in.Path)
		}
		reply(w, map[string]any{"ok": ok})
	})
	api("ping", func(w http.ResponseWriter, r *http.Request) { reply(w, map[string]any{"ok": true}) })
	api("quit", func(w http.ResponseWriter, r *http.Request) {
		reply(w, map[string]any{"ok": true})
		go func() { time.Sleep(300 * time.Millisecond); os.Exit(0) }()
	})
	return mux
}

func main() {
	port := flag.Int("port", 0, "시험용: 포트를 정해요")
	tok := flag.String("token", "", "시험용: 토큰을 정해요")
	stay := flag.Bool("stay", false, "시험용: 창이 닫혀도 끝내지 않아요")
	flag.Parse()

	a := &app{places: places(), token: *tok, lastPing: time.Now()}
	if a.token == "" {
		b := make([]byte, 16)
		if _, err := rand.Read(b); err != nil {
			os.Exit(1)
		}
		a.token = hex.EncodeToString(b)
	}
	// 내 컴퓨터 안에서만 접속할 수 있어요.
	ln, err := net.Listen("tcp", fmt.Sprintf("127.0.0.1:%d", *port))
	if err != nil {
		os.Exit(1)
	}
	a.host = ln.Addr().String()
	openUI("http://" + a.host + "/?t=" + a.token)
	if !*stay {
		go func() { // 창을 닫으면 프로그램도 알아서 끝나요.
			for {
				time.Sleep(10 * time.Second)
				a.mu.Lock()
				idle := time.Since(a.lastPing)
				busy := a.scanning
				a.mu.Unlock()
				if idle > 3*time.Minute && !busy {
					os.Exit(0)
				}
			}
		}()
	}
	http.Serve(ln, a.handler())
}
