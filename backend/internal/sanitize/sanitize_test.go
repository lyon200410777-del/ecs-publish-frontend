package sanitize

import "testing"

func TestCheck(t *testing.T) {
	for _, text := range []string{
		"-----BEGIN PRIVATE KEY-----", "-----BEGIN RSA PRIVATE KEY-----",
		"-----BEGIN OPENSSH PRIVATE KEY-----", "-----BEGIN ENCRYPTED PRIVATE KEY-----",
		"-----BEGIN EC PRIVATE KEY-----", "-----BEGIN PGP PRIVATE KEY BLOCK-----",
		"token=ghp_example", "github_pat_123", "AKIA123", "LTAI123", "key: sk-test",
		"alice+ops@company.test", "dev@example.org.bad", "x@sub.example.com",
		"https://8.8.8.8:443", "172.32.0.1", "192.0.3.1", "127.0.0.1,1.1.1.1",
	} {
		if Check(text) == nil {
			t.Errorf("accepted %q", text)
		}
	}
	for _, text := range []string{
		"user@example.com", "foo+bar@EXAMPLE.ORG", "a@example.net.", "123+abc@users.noreply.github.com",
		"10.0.0.1 172.16.0.0 172.31.255.255 192.168.1.1", "127.0.0.1:443 127.1.2.3",
		"0.0.0.0 255.255.255.255", "192.0.2.3 198.51.100.12 203.0.113.255",
		"disk-usage v1.0.0", "-----BEGIN PUBLIC KEY-----",
	} {
		if err := Check(text); err != nil {
			t.Errorf("%q: %v", text, err)
		}
	}
}
