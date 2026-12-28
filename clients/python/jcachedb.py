"""Zero-dependency Python TCP client SDK for JCacheDB."""

from __future__ import annotations

import socket
from typing import Optional


class JCacheClient:
    """Lightweight synchronous client for JCacheDB's line-based TCP server."""

    def __init__(self, host: str = "127.0.0.1", port: int = 7379, timeout: float = 5.0) -> None:
        self.host = host
        self.port = port
        self.timeout = timeout
        self._sock: Optional[socket.socket] = None
        self._reader = None

    def connect(self) -> "JCacheClient":
        self._sock = socket.create_connection((self.host, self.port), timeout=self.timeout)
        self._sock.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        self._reader = self._sock.makefile("r", encoding="utf-8", newline="\n")
        return self

    def close(self) -> None:
        if self._reader is not None:
            self._reader.close()
            self._reader = None
        if self._sock is not None:
            self._sock.close()
            self._sock = None

    def __enter__(self) -> "JCacheClient":
        return self.connect()

    def __exit__(self, exc_type, exc_val, exc_tb) -> None:
        self.close()

    def execute(self, command: str) -> str:
        if "\r" in command or "\n" in command:
            raise ValueError("Command must not contain CR or LF characters")
        if self._sock is None or self._reader is None:
            raise RuntimeError("Client is not connected")
        self._sock.sendall((command + "\r\n").encode("utf-8"))
        line = self._reader.readline()
        if not line:
            raise ConnectionError("Server closed connection")
        return line.rstrip("\r\n")

    def ping(self) -> str:
        return self.execute("PING")

    def set(self, key: str, value: str) -> str:
        return self.execute(f"SET {self._quote(key)} {self._quote(value)}")

    def set_ex(self, key: str, seconds: int, value: str) -> str:
        return self.execute(f"SET {self._quote(key)} {self._quote(value)} EX {seconds}")

    def get(self, key: str) -> Optional[str]:
        reply = self.execute(f"GET {self._quote(key)}")
        return None if reply == "NIL" else reply

    def delete(self, key: str) -> bool:
        return self.execute(f"DEL {self._quote(key)}") == "1"

    def increment(self, key: str) -> int:
        return int(self.execute(f"INCR {self._quote(key)}"))

    def db_size(self) -> int:
        return int(self.execute("DBSIZE"))

    @staticmethod
    def _quote(token: str) -> str:
        if "\r" in token or "\n" in token:
            raise ValueError("Argument must not contain CR or LF characters")
        if " " in token or '"' in token:
            escaped = token.replace("\\", "\\\\").replace('"', '\\"')
            return f'"{escaped}"'
        return token
