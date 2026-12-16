package backup

import (
	"context"
	"errors"
	"fmt"
	"os"
	"path/filepath"

	"ecs-showcase/internal/db"
)

func Snapshot(ctx context.Context, handles *db.Handles, outPath string) error {
	dest, err := filepath.Abs(outPath)
	if err != nil {
		return err
	}
	if dest == handles.Path {
		return errors.New("backup destination is the live database")
	}
	if err := os.MkdirAll(filepath.Dir(dest), 0700); err != nil {
		return err
	}
	// 独占创建空文件，既不覆盖已有备份，也防止通过别名覆盖在线库。
	f, err := os.OpenFile(dest, os.O_WRONLY|os.O_CREATE|os.O_EXCL, 0600)
	if err != nil {
		return err
	}
	if err := f.Close(); err != nil {
		os.Remove(dest)
		return err
	}
	// 让 SQLite 合并已提交的 WAL 页生成一致快照，避免直接复制在线文件。
	if _, err := handles.Write.ExecContext(ctx, "VACUUM INTO ?", dest); err != nil {
		os.Remove(dest)
		return fmt.Errorf("vacuum into: %w", err)
	}
	return os.Chmod(dest, 0600)
}
