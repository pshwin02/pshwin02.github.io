//go:build windows

package main

import (
	"os"
	"path/filepath"
	"testing"
)

// 진짜 윈도우에서: 휴지통으로 보내기, 드라이브 읽기, 폴더 찾기가 되는지 봐요.
func TestWindowsRecycleAndDrives(t *testing.T) {
	if os.Getenv("CI") == "" {
		t.Skip("휴지통을 비우는 시험이라 빌드 서버에서만 돌려요")
	}
	dir := t.TempDir()
	a, b := filepath.Join(dir, "한글 이름 파일.txt"), filepath.Join(dir, "second.bin")
	os.WriteFile(a, []byte("hello"), 0o644)
	os.WriteFile(b, make([]byte, 4096), 0o644)
	recycle([]string{a, b})
	for _, p := range []string{a, b} {
		if _, err := os.Stat(p); !os.IsNotExist(err) {
			t.Errorf("휴지통으로 가지 않았어요: %s", p)
		}
	}
	size, count := binInfo()
	t.Logf("휴지통: %d바이트, %d개", size, count)
	if count < 2 {
		t.Errorf("휴지통에 2개 이상 있어야 해요: %d", count)
	}
	emptyBin()
	if _, c := binInfo(); c != 0 {
		t.Errorf("휴지통이 비워지지 않았어요: %d", c)
	}
	d := drives()
	t.Logf("드라이브: %+v", d)
	if len(d) == 0 || d[0].Total == 0 || d[0].Free > d[0].Total {
		t.Errorf("드라이브 정보가 이상해요: %+v", d)
	}
	p := places()
	t.Logf("살펴볼 곳: %+v", p)
	if p.Home == "" || p.Downloads == "" || len(p.User) < 3 || len(p.Temp) == 0 {
		t.Errorf("폴더를 못 찾았어요: %+v", p)
	}
}
