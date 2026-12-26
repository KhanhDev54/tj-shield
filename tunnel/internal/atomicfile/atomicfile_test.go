package atomicfile

import (
	"errors"
	"io"
	"os"
	"path/filepath"
	"testing"
)

func TestWriteReplacesOnlyWhenComplete(t *testing.T) {
	path := filepath.Join(t.TempDir(), "f")
	put := func(content string, fail error) error {
		return Write(path, func(w io.Writer) error {
			io.WriteString(w, content)
			return fail
		})
	}
	if err := put("old", nil); err != nil {
		t.Fatal(err)
	}
	open, err := os.Open(path)
	if err != nil {
		t.Fatal(err)
	}
	defer open.Close()

	full := errors.New("disk full")
	if err := put("half", full); !errors.Is(err, full) {
		t.Fatalf("err = %v, want %v", err, full)
	}
	if got, _ := os.ReadFile(path); string(got) != "old" {
		t.Errorf("after a failed write: %q, want the old content", got)
	}

	if err := put("new", nil); err != nil {
		t.Fatal(err)
	}
	if got, _ := os.ReadFile(path); string(got) != "new" {
		t.Errorf("content = %q, want new", got)
	}
	if got, _ := io.ReadAll(open); string(got) != "old" {
		t.Errorf("reader of the replaced file got %q, want old", got)
	}
	if files, _ := os.ReadDir(filepath.Dir(path)); len(files) != 1 {
		t.Errorf("%d files left, want 1", len(files))
	}
}
