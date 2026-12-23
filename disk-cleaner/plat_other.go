//go:build !windows

package main

import (
	"fmt"
	"io/fs"
	"os"
	"path/filepath"
	"strings"
	"syscall"
)

// 윈도우가 아닌 곳에서는 시험용으로만 돌아요. DC_HOME 폴더를 "내 폴더"로 봐요.

var testHome string

func places() Places {
	if testHome == "" {
		testHome = os.Getenv("DC_HOME")
	}
	if testHome == "" {
		testHome, _ = os.MkdirTemp("", "dc-home")
	}
	home := testHome
	j := func(s ...string) string { return filepath.Join(append([]string{home}, s...)...) }
	return Places{Home: home, Downloads: j("Downloads"),
		User:   []string{j("Downloads"), j("Desktop"), j("Documents")},
		Temp:   []string{j("tmp")},
		Caches: []CacheDir{{"Chrome 캐시", j("cache", "Chrome")}}}
}

type Drive struct {
	Name  string `json:"name"`
	Total uint64 `json:"total"`
	Free  uint64 `json:"free"`
}

func drives() []Drive {
	var st syscall.Statfs_t
	if syscall.Statfs("/", &st) != nil {
		return nil
	}
	return []Drive{{"C:", st.Blocks * uint64(st.Bsize), st.Bavail * uint64(st.Bsize)}}
}

var trash string

func trashDir() string {
	if trash == "" {
		trash, _ = os.MkdirTemp("", "dc-trash")
	}
	return trash
}

func recycle(paths []string) {
	os.MkdirAll(trashDir(), 0o755)
	for i, p := range paths {
		os.Rename(p, filepath.Join(trashDir(), fmt.Sprintf("%d-%s", i, filepath.Base(p))))
	}
}

func binInfo() (size int64, count int64) {
	filepath.WalkDir(trashDir(), func(_ string, d fs.DirEntry, err error) error {
		if err == nil && d.Type().IsRegular() {
			if i, e := d.Info(); e == nil {
				size += i.Size()
				count++
			}
		}
		return nil
	})
	return
}

func emptyBin() error              { return os.RemoveAll(trashDir()) }
func openUI(url string)            { fmt.Println("열 주소:", url) }
func reveal(path string)           {}
func cloudOnly(fs.FileInfo) bool   { return false }
func hidden(info fs.FileInfo) bool { return strings.HasPrefix(info.Name(), ".") }
