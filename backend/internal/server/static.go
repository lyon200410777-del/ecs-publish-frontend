package server

import (
	"io/fs"
	"net/http"
	"os"
	"path"
	"strings"
)

func securityHeaders(next http.Handler) http.Handler {
	// 站点资源全部同源，禁用外部脚本、嵌入页面和不需要的设备权限。
	const csp = "default-src 'self'; base-uri 'self'; object-src 'none'; frame-ancestors 'none'; form-action 'self'"
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		h := w.Header()
		h.Set("X-Content-Type-Options", "nosniff")
		h.Set("X-Frame-Options", "DENY")
		h.Set("Referrer-Policy", "strict-origin-when-cross-origin")
		h.Set("Permissions-Policy", "camera=(), microphone=(), geolocation=()")
		h.Set("Content-Security-Policy", csp)
		next.ServeHTTP(w, r)
	})
}

func (s *server) static(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet && r.Method != http.MethodHead {
		w.Header().Set("Allow", "GET, HEAD")
		http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
		return
	}
	name := strings.TrimSuffix(strings.TrimPrefix(r.URL.Path, "/"), "/")
	if name == "" {
		name = "index.html"
	}
	if name == "api" || strings.HasPrefix(name, "api/") {
		apiNotFound(w, r)
		return
	}
	manifest := strings.EqualFold(strings.TrimRight(name, ". "), "build-info.json")
	if manifest || !fs.ValidPath(name) || strings.ContainsAny(name, "\\:") {
		http.NotFound(w, r)
		return
	}
	asset := name == "assets" || strings.HasPrefix(name, "assets/")
	file, err := os.OpenInRoot(s.staticDir, name)
	if err != nil {
		// 只有页面路由可以回退到首页，丢失的脚本或样式必须明确返回 404。
		ext := strings.ToLower(path.Ext(name))
		if asset || (ext != "" && ext != ".html") {
			http.NotFound(w, r)
			return
		}
		file, err = os.OpenInRoot(s.staticDir, "index.html")
		if err != nil {
			http.NotFound(w, r)
			return
		}
	}
	defer file.Close()
	info, err := file.Stat()
	if err != nil || !info.Mode().IsRegular() {
		http.NotFound(w, r)
		return
	}
	if asset {
		w.Header().Set("Cache-Control", "public, max-age=31536000, immutable")
	} else if strings.EqualFold(path.Ext(info.Name()), ".html") {
		w.Header().Set("Cache-Control", "no-cache")
	}
	http.ServeContent(w, r, info.Name(), info.ModTime(), file)
}
