package main

import (
	"crypto/sha256"
	"encoding/hex"
	"io"
	"io/fs"
	"os"
	"path/filepath"
	"sort"
	"strings"
	"time"
)

// Rules 는 "무엇을 지워도 되는 것으로 볼지"의 기준이에요. 화면에서 바꿀 수 있어요.
type Rules struct {
	TempDays      int `json:"tempDays"`      // 임시 파일: 이 날수보다 오래된 것
	DownloadDays  int `json:"downloadDays"`  // 다운로드 폴더: 이 날수 동안 안 바뀐 것
	InstallerDays int `json:"installerDays"` // 설치 파일·압축 파일: 받은 지 이 날수가 넘은 것
	BigMB         int `json:"bigMB"`         // 큰 파일: 이 크기 이상
	DupMinMB      int `json:"dupMinMB"`      // 중복 파일: 이 크기 이상만 비교
}

func defaultRules() Rules {
	return Rules{TempDays: 7, DownloadDays: 90, InstallerDays: 30, BigMB: 500, DupMinMB: 10}
}

func (r Rules) fix() Rules {
	d := defaultRules()
	clamp := func(v, lo, hi, def int) int {
		if v < lo || v > hi {
			return def
		}
		return v
	}
	// 0일이나 0MB처럼 "전부 지워" 가 되는 값은 받지 않아요.
	r.TempDays = clamp(r.TempDays, 1, 3650, d.TempDays)
	r.DownloadDays = clamp(r.DownloadDays, 7, 3650, d.DownloadDays)
	r.InstallerDays = clamp(r.InstallerDays, 7, 3650, d.InstallerDays)
	r.BigMB = clamp(r.BigMB, 50, 1000000, d.BigMB)
	r.DupMinMB = clamp(r.DupMinMB, 1, 1000000, d.DupMinMB)
	return r
}

type Item struct {
	Path  string `json:"path"`
	Size  int64  `json:"size"`
	Mod   int64  `json:"mod"` // 마지막으로 바뀐 때 (유닉스 초)
	Note  string `json:"note,omitempty"`
	Group int    `json:"group,omitempty"` // 중복 묶음 번호
}

// Category 의 Mode: "recycle" 휴지통으로(되돌릴 수 있음), "temp"·"cache" 바로 삭제
type Category struct {
	ID    string `json:"id"`
	Title string `json:"title"`
	Why   string `json:"why"`
	Safe  bool   `json:"safe"` // 지워도 문제없는 종류라 미리 골라 둬도 되는지
	Mode  string `json:"mode"`
	Total int64  `json:"total"`
	Count int    `json:"count"`
	Items []Item `json:"items"`
	More  int    `json:"more"` // 목록에 다 못 담은 개수
}

type Folder struct {
	Path string `json:"path"`
	Size int64  `json:"size"`
}

type Result struct {
	Categories []Category `json:"categories"`
	Folders    []Folder   `json:"folders"`
	Files      int64      `json:"files"`
	Bytes      int64      `json:"bytes"`
	Seconds    float64    `json:"seconds"`
	Rules      Rules      `json:"rules"`
}

type CacheDir struct {
	Name string
	Path string
}

// Places 는 살펴볼 곳이에요. 여기에 없는 곳(윈도우 폴더, 프로그램 폴더 등)은 건드리지 않아요.
type Places struct {
	Home      string
	Downloads string
	User      []string // 다운로드, 바탕 화면, 문서, 사진, 동영상, 음악
	Temp      []string
	Caches    []CacheDir
}

const maxItems = 1000

var installerExt = map[string]bool{".exe": true, ".msi": true, ".zip": true, ".7z": true, ".rar": true,
	".iso": true, ".apk": true, ".dmg": true, ".pkg": true, ".alz": true, ".egg": true}

type file struct {
	path string
	size int64
	mod  time.Time
}

func under(path, dir string) bool {
	if dir == "" {
		return false
	}
	rel, err := filepath.Rel(dir, path)
	return err == nil && rel != ".." && !strings.HasPrefix(rel, ".."+string(filepath.Separator))
}

// walk 는 폴더 안의 보통 파일만 돌려줘요.
// 바로 가기 폴더(링크, 정션)는 따라가지 않아요. 따라가면 엉뚱한 곳의 파일을 지울 수 있어서요.
func walk(root string, stop func() bool, fn func(f file, info fs.FileInfo)) {
	filepath.WalkDir(root, func(p string, d fs.DirEntry, err error) error {
		if stop() {
			return filepath.SkipAll
		}
		if err != nil {
			if d != nil && d.IsDir() {
				return filepath.SkipDir
			}
			return nil
		}
		if d.IsDir() || !d.Type().IsRegular() {
			return nil
		}
		info, err := d.Info()
		if err != nil || cloudOnly(info) {
			return nil // 클라우드에만 있는 파일은 내 디스크를 차지하지 않아요.
		}
		fn(file{p, info.Size(), info.ModTime()}, info)
		return nil
	})
}

func capItems(c *Category, items []Item) {
	sort.SliceStable(items, func(i, j int) bool { return items[i].Size > items[j].Size })
	for _, it := range items {
		c.Total += it.Size
	}
	c.Count = len(items)
	if len(items) > maxItems {
		c.More = len(items) - maxItems
		items = items[:maxItems]
	}
	if items == nil {
		items = []Item{}
	}
	c.Items = items
}

func scan(pl Places, rules Rules, now time.Time, stop func() bool, progress func(phase string, files int64)) Result {
	rules = rules.fix()
	start := time.Now()
	res := Result{Rules: rules}
	old := func(t time.Time, days int) bool { return now.Sub(t) > time.Duration(days)*24*time.Hour }
	item := func(f file) Item { return Item{Path: f.path, Size: f.size, Mod: f.mod.Unix()} }

	// 1) 임시 파일
	progress("임시 파일을 보고 있어요", 0)
	var temp []Item
	for _, t := range pl.Temp {
		walk(t, stop, func(f file, _ fs.FileInfo) {
			if old(f.mod, rules.TempDays) {
				temp = append(temp, item(f))
			}
		})
	}

	// 2) 브라우저 캐시 (폴더 통째로 한 줄)
	progress("브라우저 캐시를 보고 있어요", 0)
	var caches []Item
	for _, c := range pl.Caches {
		var size int64
		var last time.Time
		walk(c.Path, stop, func(f file, _ fs.FileInfo) {
			size += f.size
			if f.mod.After(last) {
				last = f.mod
			}
		})
		if size >= 1<<20 {
			caches = append(caches, Item{Path: c.Path, Size: size, Mod: last.Unix(), Note: c.Name})
		}
	}

	// 3) 내 폴더 전체를 한 번 훑어요.
	var installers, downloads, big []Item
	bySize := map[int64][]file{}
	buckets := map[string]int64{}
	isTemp := func(p string) bool {
		for _, t := range pl.Temp {
			if under(p, t) {
				return true
			}
		}
		return false
	}
	inUser := func(p string) bool {
		for _, u := range pl.User {
			if under(p, u) {
				return true
			}
		}
		return false
	}
	seenRoot := map[string]bool{}
	roots := []string{pl.Home}
	for _, u := range pl.User { // 다른 드라이브로 옮겨 둔 문서 폴더도 봐요.
		if u != "" && !under(u, pl.Home) {
			roots = append(roots, u)
		}
	}
	for _, root := range roots {
		if root == "" || seenRoot[root] {
			continue
		}
		seenRoot[root] = true
		walk(root, stop, func(f file, info fs.FileInfo) {
			res.Files++
			res.Bytes += f.size
			if res.Files%2000 == 0 {
				progress("파일을 세고 있어요", res.Files)
			}
			// 어느 폴더가 큰지: 내 폴더 아래 두 단계까지 묶어요.
			if rel, err := filepath.Rel(root, f.path); err == nil {
				parts := strings.Split(rel, string(filepath.Separator))
				switch {
				case len(parts) >= 3:
					buckets[filepath.Join(root, parts[0], parts[1])] += f.size
				case len(parts) == 2:
					buckets[filepath.Join(root, parts[0])] += f.size
				}
			}
			if !inUser(f.path) || isTemp(f.path) || hidden(info) {
				return
			}
			if under(f.path, pl.Downloads) {
				ext := strings.ToLower(filepath.Ext(f.path))
				if installerExt[ext] && old(f.mod, rules.InstallerDays) {
					installers = append(installers, item(f))
				} else if !installerExt[ext] && old(f.mod, rules.DownloadDays) {
					downloads = append(downloads, item(f))
				}
			}
			if f.size >= int64(rules.BigMB)<<20 {
				big = append(big, item(f))
			}
			if f.size >= int64(rules.DupMinMB)<<20 {
				bySize[f.size] = append(bySize[f.size], f)
			}
		})
	}

	// 4) 중복 파일: 크기가 같은 것끼리만 내용을 비교해요.
	var dups []Item
	group := 0
	sizes := make([]int64, 0, len(bySize))
	for s, fs := range bySize {
		if len(fs) > 1 {
			sizes = append(sizes, s)
		}
	}
	sort.Slice(sizes, func(i, j int) bool { return sizes[i] > sizes[j] })
	for n, s := range sizes {
		if stop() {
			break
		}
		progress("같은 파일을 찾고 있어요", int64(n))
		byHash := map[string][]file{}
		quick := map[string][]file{}
		for _, f := range bySize[s] {
			if h := hashFile(f.path, true); h != "" {
				quick[h] = append(quick[h], f)
			}
		}
		for _, fs := range quick {
			if len(fs) < 2 {
				continue
			}
			for _, f := range fs { // 앞뒤만 같은 파일일 수 있어서, 전체를 다시 확인해요.
				if h := hashFile(f.path, false); h != "" {
					byHash[h] = append(byHash[h], f)
				}
			}
		}
		keys := make([]string, 0, len(byHash))
		for k, fs := range byHash {
			if len(fs) > 1 {
				keys = append(keys, k)
			}
		}
		sort.Strings(keys)
		for _, k := range keys {
			group++
			fs := byHash[k]
			sort.Slice(fs, func(i, j int) bool { return fs[i].mod.Before(fs[j].mod) })
			for _, f := range fs {
				it := item(f)
				it.Group = group
				dups = append(dups, it)
			}
		}
	}

	cats := []Category{
		{ID: "temp", Title: "임시 파일", Safe: true, Mode: "temp",
			Why: "프로그램이 쓰다 남긴 파일이에요. 지워도 문제없어요. 사용 중인 파일은 알아서 건너뛰어요."},
		{ID: "cache", Title: "브라우저 캐시", Safe: true, Mode: "cache",
			Why: "웹 페이지를 빨리 띄우려고 저장해 둔 것이에요. 지우면 처음 한 번만 조금 느리게 열려요. 로그인과 즐겨찾기는 그대로예요."},
		{ID: "installer", Title: "다운로드의 오래된 설치·압축 파일", Mode: "recycle",
			Why: "설치하고 나면 보통 다시 쓰지 않는 파일이에요. 휴지통으로 가요."},
		{ID: "download", Title: "다운로드의 오래된 파일", Mode: "recycle",
			Why: "오랫동안 그대로 둔 파일이에요. 필요한 게 섞여 있을 수 있으니 훑어보고 고르세요. 휴지통으로 가요."},
		{ID: "dup", Title: "같은 파일이 여러 개", Mode: "recycle",
			Why: "내용이 완전히 같은 파일이에요. 묶음마다 하나는 꼭 남겨요. 휴지통으로 가요."},
		{ID: "big", Title: "큰 파일", Mode: "recycle",
			Why: "자리를 많이 차지하는 파일이에요. 지워도 되는지는 직접 판단해야 해요. 휴지통으로 가요."},
	}
	capItems(&cats[0], temp)
	capItems(&cats[1], caches)
	capItems(&cats[2], installers)
	capItems(&cats[3], downloads)
	// 중복은 묶음이 흩어지지 않게 크기 순 정렬 대신 묶음 순으로 둬요.
	for _, it := range dups {
		cats[4].Total += it.Size
	}
	cats[4].Count = len(dups)
	if len(dups) > maxItems {
		cut := maxItems
		for cut > 0 && dups[cut].Group == dups[cut-1].Group {
			cut-- // 묶음 중간에서 자르지 않아요.
		}
		cats[4].More = len(dups) - cut
		dups = dups[:cut]
	}
	if dups == nil {
		dups = []Item{}
	}
	cats[4].Items = dups
	capItems(&cats[5], big)
	res.Categories = cats

	for p, s := range buckets {
		res.Folders = append(res.Folders, Folder{p, s})
	}
	sort.Slice(res.Folders, func(i, j int) bool { return res.Folders[i].Size > res.Folders[j].Size })
	if len(res.Folders) > 12 {
		res.Folders = res.Folders[:12]
	}
	res.Seconds = time.Since(start).Seconds()
	return res
}

// hashFile: quick 이면 앞뒤 1MB만, 아니면 전체를 읽어 지문을 만들어요.
func hashFile(path string, quick bool) string {
	f, err := os.Open(path)
	if err != nil {
		return ""
	}
	defer f.Close()
	h := sha256.New()
	if quick {
		const part = 1 << 20
		if _, err := io.CopyN(h, f, part); err != nil && err != io.EOF {
			return ""
		}
		if st, err := f.Stat(); err == nil && st.Size() > 2*part {
			if _, err := f.Seek(-part, io.SeekEnd); err != nil {
				return ""
			}
			if _, err := io.Copy(h, f); err != nil {
				return ""
			}
		}
	} else if _, err := io.Copy(h, f); err != nil {
		return ""
	}
	return hex.EncodeToString(h.Sum(nil))
}
