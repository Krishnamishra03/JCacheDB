/**
 * Zero-dependency Node.js TCP client SDK for JCacheDB.
 */
import net from 'node:net';

export class JCacheClient {
  constructor({ host = '127.0.0.1', port = 7379, timeoutMs = 5000 } = {}) {
    this.host = host;
    this.port = port;
    this.timeoutMs = timeoutMs;
    this.socket = null;
    this.buffer = '';
    this.pending = [];
  }

  connect() {
    return new Promise((resolve, reject) => {
      const sock = net.createConnection({ host: this.host, port: this.port });
      sock.setNoDelay(true);
      sock.setTimeout(this.timeoutMs);

      sock.once('connect', () => {
        this.socket = sock;
        resolve(this);
      });
      sock.once('error', reject);
      sock.on('data', (chunk) => {
        this.buffer += chunk.toString('utf8');
        let idx;
        while ((idx = this.buffer.indexOf('\n')) !== -1) {
          const line = this.buffer.slice(0, idx).replace(/\r$/, '');
          this.buffer = this.buffer.slice(idx + 1);
          const waiter = this.pending.shift();
          if (waiter) waiter.resolve(line);
        }
      });
      sock.on('close', () => {
        while (this.pending.length > 0) {
          this.pending.shift().reject(new Error('Connection closed'));
        }
      });
    });
  }

  execute(command) {
    if (command.includes('\r') || command.includes('\n')) {
      return Promise.reject(new Error('Command must not contain CR or LF characters'));
    }
    if (!this.socket) {
      return Promise.reject(new Error('Client is not connected'));
    }
    return new Promise((resolve, reject) => {
      this.pending.push({ resolve, reject });
      this.socket.write(`${command}\r\n`, 'utf8', (err) => {
        if (err) {
          const idx = this.pending.findIndex((p) => p.reject === reject);
          if (idx !== -1) this.pending.splice(idx, 1);
          reject(err);
        }
      });
    });
  }

  ping() { return this.execute('PING'); }
  set(key, value) { return this.execute(`SET ${quote(key)} ${quote(value)}`); }
  setEx(key, seconds, value) { return this.execute(`SET ${quote(key)} ${quote(value)} EX ${seconds}`); }
  async get(key) {
    const res = await this.execute(`GET ${quote(key)}`);
    return res === 'NIL' ? null : res;
  }
  async delete(key) { return (await this.execute(`DEL ${quote(key)}`)) === '1'; }
  async increment(key) { return Number(await this.execute(`INCR ${quote(key)}`)); }
  async dbSize() { return Number(await this.execute('DBSIZE')); }

  close() {
    if (this.socket) {
      this.socket.end();
      this.socket.destroy();
      this.socket = null;
    }
  }
}

function quote(token) {
  const s = String(token);
  if (s.includes('\r') || s.includes('\n')) {
    throw new Error('Argument must not contain CR or LF characters');
  }
  if (s.includes(' ') || s.includes('"')) {
    return `"${s.replace(/\\/g, '\\\\').replace(/"/g, '\\"')}"`;
  }
  return s;
}
