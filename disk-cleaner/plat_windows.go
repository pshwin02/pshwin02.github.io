//go:build windows

package main

import (
	"io/fs"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"syscall"
	"unsafe"

	"golang.org/x/sys/windows"
)

func known(id *windows.KNOWNFOLDERID) string {
	p, err := windows.KnownFolderPath(id, 0)
	if err != nil {
		return ""
	}
	return p
}

func places() Places {
	home, _ := os.UserHomeDir()
	p := Places{Home: home, Downloads: known(windows.FOLDERID_Downloads)}
	// 폴더를 원드라이브나 다른 드라이브로 옮겨 놨어도 윈도우가 알려 주는 진짜 자리를 써요.
	for _, id := range []*windows.KNOWNFOLDERID{windows.FOLDERID_Downloads, windows.FOLDERID_Desktop,
		windows.FOLDERID_Documents, windows.FOLDERID_Pictures, windows.FOLDERID_Videos, windows.FOLDERID_Music} {
		if d := known(id); d != "" {
			p.User = append(p.User, d)
		}
	}
	if t := os.TempDir(); t != "" {
		p.Temp = append(p.Temp, t)
	}
	local := known(windows.FOLDERID_LocalAppData)
	if local != "" {
		for _, b := range [][2]string{{"Chrome", `Google\Chrome\User Data`}, {"Edge", `Microsoft\Edge\User Data`},
			{"웨일", `Naver\Naver Whale\User Data`}} {
			profiles, _ := filepath.Glob(filepath.Join(local, b[1], "*"))
			for _, prof := range profiles {
				name := filepath.Base(prof)
				if name != "Default" && !strings.HasPrefix(name, "Profile ") {
					continue
				}
				for _, sub := range []string{"Cache", "Code Cache", "GPUCache", `Service Worker\CacheStorage`} {
					d := filepath.Join(prof, sub)
					if st, err := os.Stat(d); err == nil && st.IsDir() {
						p.Caches = append(p.Caches, CacheDir{b[0] + " 캐시", d})
					}
				}
			}
		}
	}
	return p
}

type Drive struct {
	Name  string `json:"name"`
	Total uint64 `json:"total"`
	Free  uint64 `json:"free"`
}

func drives() []Drive {
	var out []Drive
	mask, err := windows.GetLogicalDrives()
	if err != nil {
		return out
	}
	for i := 0; i < 26; i++ {
		if mask&(1<<uint(i)) == 0 {
			continue
		}
		root := string(rune('A'+i)) + `:\`
		ptr, _ := windows.UTF16PtrFromString(root)
		if windows.GetDriveType(ptr) != windows.DRIVE_FIXED {
			continue
		}
		var avail, total, free uint64
		if windows.GetDiskFreeSpaceEx(ptr, &avail, &total, &free) == nil && total > 0 {
			out = append(out, Drive{root[:2], total, avail})
		}
	}
	return out
}

var (
	shell32           = windows.NewLazySystemDLL("shell32.dll")
	procFileOperation = shell32.NewProc("SHFileOperationW")
	procQueryRecycle  = shell32.NewProc("SHQueryRecycleBinW")
	procEmptyRecycle  = shell32.NewProc("SHEmptyRecycleBinW")
)

type shFileOp struct {
	hwnd  uintptr
	fn    uint32
	from  *uint16
	to    *uint16
	flags uint16
	abort int32
	names uintptr
	title *uint16
}

// recycle 은 파일을 휴지통으로 보내요. 그래서 실수해도 되살릴 수 있어요.
func recycle(paths []string) {
	const chunk = 100
	for len(paths) > 0 {
		n := len(paths)
		if n > chunk {
			n = chunk
		}
		var buf []uint16
		for _, p := range paths[:n] {
			u, err := windows.UTF16FromString(p)
			if err != nil {
				continue
			}
			buf = append(buf, u...) // 끝의 0까지 들어가요.
		}
		buf = append(buf, 0) // 목록의 끝
		if len(buf) > 1 {
			op := shFileOp{fn: 3 /* FO_DELETE */, from: &buf[0],
				flags: 0x40 /* 휴지통으로 */ | 0x10 /* 묻지 않기 */ | 0x4 /* 창 없이 */ | 0x400 /* 오류 창 없이 */}
			procFileOperation.Call(uintptr(unsafe.Pointer(&op)))
		}
		paths = paths[n:]
	}
}

type shQueryRBInfo struct {
	cbSize uint32
	size   int64
	items  int64
}

func binInfo() (int64, int64) {
	info := shQueryRBInfo{}
	info.cbSize = uint32(unsafe.Sizeof(info))
	r, _, _ := procQueryRecycle.Call(0, uintptr(unsafe.Pointer(&info)))
	if r != 0 {
		return 0, 0
	}
	return info.size, info.items
}

func emptyBin() error {
	// 묻는 창, 진행 창, 소리 없이 비워요. 이미 비어 있으면 오류를 돌려주는데, 그건 괜찮아요.
	procEmptyRecycle.Call(0, 0, 0x7)
	return nil
}

func quiet(cmd *exec.Cmd) *exec.Cmd {
	cmd.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
	return cmd
}

// openUI 는 엣지를 "앱 창"으로 열어요. 안 되면 기본 브라우저로 열어요.
func openUI(url string) {
	if quiet(exec.Command("cmd", "/c", "start", "", "msedge", "--app="+url, "--window-size=1120,860")).Run() != nil {
		quiet(exec.Command("rundll32", "url.dll,FileProtocolHandler", url)).Start()
	}
}

func reveal(path string) {
	exec.Command("explorer", "/select,"+path).Start()
}

func attrs(info fs.FileInfo) uint32 {
	if d, ok := info.Sys().(*syscall.Win32FileAttributeData); ok {
		return d.FileAttributes
	}
	return 0
}

// 원드라이브처럼 "클라우드에만 있는" 파일. 읽으면 내려받기가 시작되므로 건드리지 않아요.
func cloudOnly(info fs.FileInfo) bool {
	return attrs(info)&(0x1000 /* OFFLINE */ |0x40000 /* RECALL_ON_OPEN */ |0x400000 /* RECALL_ON_DATA_ACCESS */) != 0
}

func hidden(info fs.FileInfo) bool {
	return attrs(info)&(windows.FILE_ATTRIBUTE_HIDDEN|windows.FILE_ATTRIBUTE_SYSTEM) != 0
}
