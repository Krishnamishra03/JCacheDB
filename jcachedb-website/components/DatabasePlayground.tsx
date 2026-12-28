'use client';

import { FormEvent, useEffect, useState } from 'react';
import { motion, AnimatePresence } from 'framer-motion';
import { Terminal, Play, RotateCcw } from 'lucide-react';

interface Entry {
  value: string;
  expiresAt: number | null;
}

const DATASETS: Record<string, Record<string, string>> = {
  Ecommerce: { 'cart:101': 'laptop,mouse', 'stock:sku9': '14', 'coupon': 'SAVE20' },
  Agriculture: { 'farm:indore': 'wheat', 'weather:temp': '29C', 'soil:moisture': '62%' },
  School: { 'student:1': 'Alex', 'attendance:today': '94%', 'bus:101': 'Main Gate' },
  Chat: { 'room:general': 'online:12', 'last:msg': 'Hello!', 'typing': 'alice' }
};

export default function DatabasePlayground() {
  const [store, setStore] = useState<Record<string, Entry>>({
    name: { value: 'Alex', expiresAt: null },
    city: { value: 'Indore', expiresAt: null }
  });
  const [input, setInput] = useState('');
  const [log, setLog] = useState<{ cmd: string; res: string }[]>([
    { cmd: 'SET name Alex', res: 'OK' },
    { cmd: 'SET city Indore', res: 'OK' }
  ]);
  const [highlightKey, setHighlightKey] = useState<string | null>(null);
  const [now, setNow] = useState(() => Date.now());

  useEffect(() => {
    const id = setInterval(() => {
      const ts = Date.now();
      setNow(ts);
      setStore((prev) => {
        let changed = false;
        const next = { ...prev };
        for (const [k, v] of Object.entries(next)) {
          if (v.expiresAt !== null && ts >= v.expiresAt) {
            delete next[k];
            changed = true;
          }
        }
        return changed ? next : prev;
      });
    }, 500);
    return () => clearInterval(id);
  }, []);

  const runCommand = (raw: string) => {
    const trimmed = raw.trim();
    if (!trimmed) return;
    const parts = trimmed.match(/(?:[^\s"]+|"[^"]*")+/g)?.map((s) => s.replace(/^"|"$/g, '')) ?? [];
    const cmd = (parts[0] ?? '').toUpperCase();
    let res = '';

    if (cmd === 'SET' && parts.length >= 3) {
      const key = parts[1];
      const val = parts[2];
      let expiresAt: number | null = null;
      if (parts.length >= 5 && parts[3].toUpperCase() === 'EX') {
        const secs = Number(parts[4]);
        if (!Number.isNaN(secs) && secs > 0) expiresAt = Date.now() + secs * 1000;
      }
      setStore((p) => ({ ...p, [key]: { value: val, expiresAt } }));
      setHighlightKey(key);
      res = 'OK';
    } else if (cmd === 'GET' && parts.length === 2) {
      const entry = store[parts[1]];
      setHighlightKey(parts[1]);
      res = entry ? `"${entry.value}"` : '(nil)';
    } else if (cmd === 'DEL' && parts.length >= 2) {
      const exists = parts[1] in store;
      setStore((p) => {
        const n = { ...p };
        delete n[parts[1]];
        return n;
      });
      res = exists ? '(integer) 1' : '(integer) 0';
    } else if (cmd === 'EXISTS' && parts.length === 2) {
      res = parts[1] in store ? '(integer) 1' : '(integer) 0';
    } else if ((cmd === 'INCR' || cmd === 'DECR') && parts.length === 2) {
      const key = parts[1];
      const cur = store[key] ? Number(store[key].value) : 0;
      if (Number.isNaN(cur)) {
        res = '-ERR value is not an integer';
      } else {
        const next = cur + (cmd === 'INCR' ? 1 : -1);
        setStore((p) => ({ ...p, [key]: { value: String(next), expiresAt: p[key]?.expiresAt ?? null } }));
        setHighlightKey(key);
        res = `(integer) ${next}`;
      }
    } else if (cmd === 'EXPIRE' && parts.length === 3) {
      const key = parts[1];
      const secs = Number(parts[2]);
      if (key in store && !Number.isNaN(secs) && secs > 0) {
        setStore((p) => ({ ...p, [key]: { ...p[key], expiresAt: Date.now() + secs * 1000 } }));
        res = '(integer) 1';
      } else {
        res = '(integer) 0';
      }
    } else if (cmd === 'TTL' && parts.length === 2) {
      const entry = store[parts[1]];
      if (!entry) res = '(integer) -2';
      else if (entry.expiresAt === null) res = '(integer) -1';
      else res = `(integer) ${Math.max(0, Math.ceil((entry.expiresAt - Date.now()) / 1000))}`;
    } else if (cmd === 'DBSIZE') {
      res = `(integer) ${Object.keys(store).length}`;
    } else if (cmd === 'CLEAR') {
      setStore({});
      res = 'OK';
    } else {
      res = '-ERR Supported: SET, GET, DEL, EXISTS, INCR, DECR, EXPIRE, TTL, DBSIZE, CLEAR';
    }

    setLog((prev) => [{ cmd: trimmed, res }, ...prev.slice(0, 14)]);
    setInput('');
  };

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    runCommand(input);
  };

  const loadDataset = (name: string) => {
    const entries: Record<string, Entry> = {};
    for (const [k, v] of Object.entries(DATASETS[name])) {
      entries[k] = { value: v, expiresAt: null };
    }
    setStore(entries);
    setLog([{ cmd: `# Loaded ${name} sample dataset`, res: 'OK' }]);
  };

  return (
    <section id="playground" className="max-w-7xl mx-auto px-4 sm:px-6 py-20">
      <div className="text-center max-w-2xl mx-auto mb-10">
        <span className="text-xs font-mono uppercase tracking-wider text-[#22C55E]">Interactive Browser Playground</span>
        <h2 className="text-3xl sm:text-4xl font-bold mt-2">Try a database directly in your browser.</h2>
        <p className="text-xs text-[#94A3B8] mt-2">
          This browser playground simulates supported database operations. It does not connect to your local files or a production database.
        </p>
      </div>

      <div className="flex flex-wrap gap-2 justify-center mb-5">
        <button type="button" onClick={() => runCommand('SET otp 458921 EX 15')} className="px-3 py-1.5 rounded-lg border border-[#F59E0B]/40 bg-[#F59E0B]/10 text-[#FCD34D] text-xs font-mono">
          Temporary OTP (EX 15)
        </button>
        <button type="button" onClick={() => runCommand('INCR visitors')} className="px-3 py-1.5 rounded-lg border border-[#22D3EE]/40 bg-[#22D3EE]/10 text-[#67E8F9] text-xs font-mono">
          INCR visitors
        </button>
        {Object.keys(DATASETS).map((ds) => (
          <button key={ds} type="button" onClick={() => loadDataset(ds)} className="px-3 py-1.5 rounded-lg border border-[#243041] bg-[#111827] hover:bg-[#151D2A] text-xs">
            Load {ds}
          </button>
        ))}
        <button type="button" onClick={() => runCommand('CLEAR')} className="px-3 py-1.5 rounded-lg border border-[#EF4444]/40 text-[#F87171] text-xs inline-flex items-center gap-1">
          <RotateCcw className="w-3 h-3" /> Reset
        </button>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5">
        {/* Terminal */}
        <div className="lg:col-span-6 rounded-2xl border border-[#243041] bg-[#0C111B] p-4 flex flex-col">
          <div className="flex items-center gap-2 text-xs font-mono text-[#94A3B8] mb-3">
            <Terminal className="w-4 h-4 text-[#6366F1]" /> JCacheDB Browser Terminal
          </div>
          <form onSubmit={handleSubmit} className="flex gap-2 mb-3">
            <input
              value={input}
              onChange={(e) => setInput(e.target.value)}
              placeholder='SET user Alex | GET user | INCR visitors'
              className="flex-1 bg-[#070A0F] border border-[#243041] rounded-lg px-3 py-2 text-xs font-mono focus:outline-none focus:border-[#6366F1]"
            />
            <button type="submit" className="px-4 py-2 rounded-lg bg-[#6366F1] hover:bg-[#5558E6] text-white text-xs font-medium inline-flex items-center gap-1">
              <Play className="w-3 h-3" /> Run
            </button>
          </form>
          <div className="space-y-2 overflow-y-auto max-h-64 font-mono text-xs flex-1">
            {log.map((item, i) => (
              <div key={i} className="rounded-lg bg-[#070A0F] border border-[#243041] p-2.5">
                <div className="text-[#A5B4FC]">JCacheDB &gt; {item.cmd}</div>
                <div className={item.res.startsWith('-ERR') ? 'text-[#F87171]' : 'text-[#22C55E]'}>{item.res}</div>
              </div>
            ))}
          </div>
        </div>

        {/* Live Memory Blocks */}
        <div className="lg:col-span-6 rounded-2xl border border-[#243041] bg-[#0C111B] p-4">
          <div className="flex items-center justify-between text-xs font-mono text-[#94A3B8] mb-3">
            <span>Live In-Memory Key-Value Store</span>
            <span className="text-[#22D3EE]">{Object.keys(store).length} keys</span>
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5 max-h-72 overflow-y-auto">
            <AnimatePresence>
              {Object.entries(store).map(([k, entry]) => {
                const ttl = entry.expiresAt ? Math.max(0, Math.ceil((entry.expiresAt - now) / 1000)) : null;
                return (
                  <motion.div
                    key={k}
                    layout
                    initial={{ opacity: 0, scale: 0.92 }}
                    animate={{ opacity: 1, scale: 1 }}
                    exit={{ opacity: 0, scale: 0.85 }}
                    className={`rounded-xl border p-3 font-mono text-xs ${
                      highlightKey === k ? 'border-[#22D3EE] bg-[#22D3EE]/10' : 'border-[#243041] bg-[#111827]'
                    }`}
                  >
                    <div className="flex justify-between items-center mb-1">
                      <span className="text-[#A5B4FC] font-semibold truncate">{k}</span>
                      {ttl !== null && <span className="text-[10px] px-1.5 py-0.5 rounded bg-[#F59E0B]/20 text-[#FBBF24]">{ttl}s</span>}
                    </div>
                    <div className="text-[#F8FAFC] truncate">&quot;{entry.value}&quot;</div>
                  </motion.div>
                );
              })}
            </AnimatePresence>
            {Object.keys(store).length === 0 && (
              <div className="col-span-2 text-center py-10 text-xs text-[#64748B]">Memory is empty. Run a SET command or load a sample dataset.</div>
            )}
          </div>
        </div>
      </div>
    </section>
  );
}
