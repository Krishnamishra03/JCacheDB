# JCacheDB LAN Server & TLS Security Guide

By default, JCacheDB binds strictly to **`127.0.0.1`** (localhost only).

> **WARNING:** Never expose an unauthenticated JCacheDB TCP port (`7379`) or Admin API (`8080`) directly to the public internet or untrusted LANs.

## Checklist Before Enabling LAN Mode

1. **Enable Authentication:** Configure salted PBKDF2 users with `AuthManager` (`ADMIN`, `READ_WRITE`, `READ_ONLY`) and enforce password verification on every remote connection.
2. **Enable TLS:** Wrap TCP sockets with Java `SSLServerSocket` (TLS 1.3 recommended) using a locally generated PKCS12 keystore (never commit `.jks`/`.p12` files or passwords to Git).
3. **Restrict Network Interface:** Bind to your specific private LAN IP (e.g., `192.168.1.100`) instead of `0.0.0.0` whenever possible.
4. **Firewall Rules (Windows PowerShell — Administrator):**
   ```powershell
   New-NetFirewallRule -DisplayName "JCacheDB LAN (7379)" -Direction Inbound -Protocol TCP -LocalPort 7379 -RemoteAddress 192.168.1.0/24 -Action Allow
   ```
5. **Admin API Protection:** Keep `jcachedb-admin-api` on `127.0.0.1:8080` or place it behind an authenticated TLS reverse proxy (Nginx / Caddy / IIS).
