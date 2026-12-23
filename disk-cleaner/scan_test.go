package main

import (
	"bytes"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"runtime"
	"strings"
	"testing"
	"time"
)

var now = time.Now()

func put(t *testing.T, path string, size int, fill byte, ageDays int) {
	t.Helper()
	if err := os.MkdirAll(filepath.Dir(path), 0o755); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(path, bytes.Repeat([]byte{fill}, size), 0o644); err != nil {
		t.Fatal(err)
	}
	when := now.Add(-time.Duration(ageDays) * 24 * time.Hour)
	if err := os.Chtimes(path, when, when); err != nil {
		t.Fatal(err)
	}
}

// 가짜 "내 폴더"를 만들어요.
func tree(t *testing.T) (Places, string) {
	home := t.TempDir()
	outside := t.TempDir()
	j := func(s ...string) string { return filepath.Join(append([]string{home}, s...)...) }
	const mb = 1 << 20
	put(t, j("Downloads", "old-setup.exe"), 1000, 'a', 40)
	put(t, j("Downloads", "new-setup.exe"), 1000, 'a', 2)
	put(t, j("Downloads", "old-report.pdf"), 1000, 'b', 100)
	put(t, j("Downloads", "recent.pdf"), 1000, 'b', 5)
	put(t, j("Downloads", "old-archive.zip"), 1000, 'c', 100) // 설치·압축 쪽으로만 가야 해요
	put(t, j("Documents", "movie.bin"), 60*mb, 'm', 3)
	put(t, j("Documents", "photo.raw"), 2*mb, 'p', 300)
	put(t, j("Desktop", "photo copy.raw"), 2*mb, 'p', 10)
	put(t, j("Desktop", "same-size-other.raw"), 2*mb, 'q', 10)
	put(t, j("Documents", "small.txt"), 10, 's', 400)
	put(t, j("tmp", "old.tmp"), 500, 't', 10)
	put(t, j("tmp", "fresh.tmp"), 500, 't', 0)
	put(t, j("cache", "Chrome", "data_0"), 2*mb, 'c', 1)
	put(t, j("AppData", "Local", "Game", "pak"), 3*mb, 'g', 1)
	put(t, j("Other", "old-thing.exe"), 1000, 'o', 500) // 내 문서 폴더 밖: 추천하지 않아요
	put(t, outside+"/huge.bin", 70*mb, 'h', 900)
	if runtime.GOOS != "windows" {
		put(t, j("Downloads", ".hidden-old.pdf"), 1000, 'h', 500)
		// 바깥을 가리키는 바로 가기 폴더. 따라가면 안 돼요.
		if err := os.Symlink(outside, j("Documents", "link")); err != nil {
			t.Fatal(err)
		}
	}
	pl := Places{Home: home, Downloads: j("Downloads"),
		User: []string{j("Downloads"), j("Desktop"), j("Documents")},
		Temp: []string{j("tmp")}, Caches: []CacheDir{{"Chrome 캐시", j("cache", "Chrome")}}}
	return pl, home
}

func names(c Category) string {
	var n []string
	for _, it := range c.Items {
		n = append(n, filepath.Base(it.Path))
	}
	return strings.Join(n, ",")
}

func run(t *testing.T, pl Places) Result {
	return scan(pl, Rules{TempDays: 7, DownloadDays: 90, InstallerDays: 30, BigMB: 50, DupMinMB: 1}, now,
		func() bool { return false }, func(string, int64) {})
}

func TestScanFollowsRules(t *testing.T) {
	pl, _ := tree(t)
	res := run(t, pl)
	want := map[string]string{
		"temp":      "old.tmp",
		"cache":     "Chrome",
		"installer": "old-setup.exe,old-archive.zip",
		"download":  "old-report.pdf",
		"dup":       "photo.raw,photo copy.raw",
		"big":       "movie.bin",
	}
	for _, c := range res.Categories {
		got := names(c)
		if c.ID == "installer" { // 크기가 같아서 순서는 따지지 않아요
			if !(strings.Contains(got, "old-setup.exe") && strings.Contains(got, "old-archive.zip") && len(c.Items) == 2) {
				t.Errorf("%s: %q", c.ID, got)
			}
			continue
		}
		if got != want[c.ID] {
			t.Errorf("%s: 나온 것 %q, 기대 %q", c.ID, got, want[c.ID])
		}
	}
	for _, c := range res.Categories {
		for _, it := range c.Items {
			if strings.Contains(it.Path, "huge.bin") || strings.Contains(it.Path, "old-thing") || strings.Contains(it.Path, "hidden") {
				t.Errorf("건드리면 안 되는 파일이 나왔어요: %s", it.Path)
			}
		}
	}
	if len(res.Folders) == 0 || !strings.HasSuffix(res.Folders[0].Path, "Documents") {
		t.Errorf("가장 큰 폴더가 Documents여야 해요: %+v", res.Folders)
	}
}

func TestRulesRejectDangerousValues(t *testing.T) {
	r := Rules{TempDays: 0, DownloadDays: -5, InstallerDays: 0, BigMB: 0, DupMinMB: 0}.fix()
	if r != defaultRules() {
		t.Errorf("0이나 음수는 기본값으로 돌아가야 해요: %+v", r)
	}
}

func TestDeleteOnlyWhatScanFound(t *testing.T) {
	pl, home := tree(t)
	res := run(t, pl)
	a := &app{places: pl}
	a.index(&res)

	keep := filepath.Join(home, "Documents", "small.txt")
	if rep := a.remove([]string{keep}); rep.Error == "" {
		t.Fatal("검사에 없는 파일을 지우라고 했는데 거절하지 않았어요")
	}
	if _, err := os.Stat(keep); err != nil {
		t.Fatal("지우면 안 되는 파일이 없어졌어요")
	}

	d1, d2 := filepath.Join(home, "Documents", "photo.raw"), filepath.Join(home, "Desktop", "photo copy.raw")
	if rep := a.remove([]string{d1, d2}); rep.Error == "" {
		t.Fatal("같은 파일을 전부 지우라고 했는데 거절하지 않았어요")
	}
	if _, err := os.Stat(d1); err != nil {
		t.Fatal("거절했는데 파일이 없어졌어요")
	}
	rep := a.remove([]string{d2})
	if rep.Error != "" || rep.Deleted != 1 || rep.Freed != 2<<20 {
		t.Fatalf("중복 하나 지우기: %+v", rep)
	}
	if rep := a.remove([]string{d1}); rep.Error == "" {
		t.Fatal("마지막 남은 하나까지 지우게 두면 안 돼요")
	}

	tmp := filepath.Join(home, "tmp", "old.tmp")
	cache := filepath.Join(home, "cache", "Chrome")
	rep = a.remove([]string{tmp, cache, tmp})
	if rep.Error != "" || rep.Deleted != 2 || rep.Freed != 500+2<<20 {
		t.Fatalf("임시·캐시 지우기: %+v", rep)
	}
	if _, err := os.Stat(filepath.Join(home, "tmp", "fresh.tmp")); err != nil {
		t.Fatal("새 임시 파일은 남아 있어야 해요")
	}
	if _, err := os.Stat(cache); err != nil {
		t.Fatal("캐시 폴더 자체는 남겨야 해요")
	}
	if rep := a.remove([]string{tmp}); rep.Error == "" {
		t.Fatal("이미 지운 것을 다시 지우라고 하면 거절해야 해요")
	}
}

func TestApiNeedsToken(t *testing.T) {
	pl, _ := tree(t)
	a := &app{places: pl, token: "secret", host: "127.0.0.1:1"}
	h := a.handler()
	call := func(host, token, path string) int {
		r := httptest.NewRequest(http.MethodPost, path, strings.NewReader(`{"paths":[]}`))
		r.Host = host
		if token != "" {
			r.Header.Set("X-Token", token)
		}
		w := httptest.NewRecorder()
		h.ServeHTTP(w, r)
		return w.Code
	}
	if c := call("127.0.0.1:1", "", "/api/delete"); c != 403 {
		t.Errorf("토큰 없이 %d", c)
	}
	if c := call("evil.example", "secret", "/api/delete"); c != 403 {
		t.Errorf("다른 주소로 %d", c)
	}
	if c := call("127.0.0.1:1", "secret", "/api/delete"); c != 200 {
		t.Errorf("정상 요청 %d", c)
	}
	if c := call("127.0.0.1:1", "", "/"); c != 403 {
		t.Errorf("토큰 없는 화면 %d", c)
	}
	r := httptest.NewRequest(http.MethodGet, "/api/overview", nil)
	r.Host = "127.0.0.1:1"
	r.Header.Set("X-Token", "secret")
	w := httptest.NewRecorder()
	h.ServeHTTP(w, r)
	var out map[string]any
	if json.Unmarshal(w.Body.Bytes(), &out) != nil || out["drives"] == nil {
		t.Errorf("개요: %s", w.Body.String())
	}
}
