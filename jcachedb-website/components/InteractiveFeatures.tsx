'use client';

import { useEffect, useState } from 'react';
import { Clock, Database, HardDrive, Layers } from 'lucide-react';

export default function InteractiveFeatures() {
  // TTL demo
  const [ttl, setTtl] = useState(15);
  useEffect(() => {
    if (ttl <= 0) return;
    const id = setTimeout(() => setTtl((v) => v - 1), 1000);
    return () => clearTimeout(id);
  }, [ttl]);

  // LRU demo (capacity 3)
  const [lru, setLru] = useState<string[]>(['A', 'B', 'C']);
  const [evicted, setEvicted] = useState<string | null>(null);
  const accessLru = (k: string) => {
    setLru((prev) => [k, ...prev.filter((x) => x !== k)]);
  };
  const insertLru = (k: string) => {
    setLru((prev) => {
      if (prev.includes(k)) return [k, ...prev.filter((x) => x !== k)];
      const next = [k, ...prev];
      if (next.length > 3) {
        const dropped = next.pop() ?? null;
        setEvicted(dropped);
      }
      return next;
    });
  };

  // Recovery demo
  const [mode, setMode] = useState<'memory' | 'snapshot' | 'aof'>('aof');
  const [crashed, setCrashed] = useState(false);

  // Multi-DB demo
  const [activeDb, setActiveDb] = useState<'Analytics' | 'Orders' | 'Ecommerce'>('Analytics');
  const dbValues = {
    Analytics: 'Daily Event Metrics',
    Orders: 'Real-Time Checkout Queue',
    Ecommerce: 'Online Storefront'
  };

  return (
    <section id="features" className="border-t border-[#243041]/60 bg-[#0C111B]/40 py-20">
      <div className="max-w-7xl mx-auto px-4 sm:px-6">
        <div className="text-center max-w-2xl mx-auto mb-10">
          <span className="text-xs font-mono uppercase tracking-wider text-[#22D3EE]">Interactive Bento Showcase</span>
          <h2 className="text-3xl sm:text-4xl font-bold mt-2">Explore what JCacheDB can do.</h2>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 gap-5">
          {/* TTL */}
          <div className="rounded-2xl border border-[#243041] bg-[#111827] p-6 space-y-4">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2 font-semibold"><Clock className="w-4 h-4 text-[#F59E0B]" /> Automatic Expiration (TTL)</div>
              <span className="text-[10px] font-mono px-2 py-0.5 rounded bg-[#22C55E]/15 text-[#22C55E]">Available</span>
            </div>
            <p className="text-xs text-[#94A3B8]">Lazy checks + min-heap sweeper remove expired keys automatically without scanning the whole DB.</p>
            <div className="rounded-xl bg-[#070A0F] border border-[#243041] p-4 flex items-center justify-between font-mono text-xs">
              <span>{ttl > 0 ? 'otp:user101 → "458921"' : 'otp:user101 → EXPIRED & REMOVED'}</span>
              <span className={ttl > 0 ? 'text-[#F59E0B] font-bold' : 'text-[#EF4444]'}>{ttl}s</span>
            </div>
            <button type="button" onClick={() => setTtl(15)} className="px-3 py-1.5 rounded-lg border border-[#243041] bg-[#151D2A] text-xs hover:bg-[#1E293B]">
              Restart 15s Timer
            </button>
          </div>

          {/* LRU */}
          <div className="rounded-2xl border border-[#243041] bg-[#111827] p-6 space-y-4">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2 font-semibold"><Layers className="w-4 h-4 text-[#6366F1]" /> Manual O(1) LRU Eviction</div>
              <span className="text-[10px] font-mono px-2 py-0.5 rounded bg-[#22C55E]/15 text-[#22C55E]">Available</span>
            </div>
            <p className="text-xs text-[#94A3B8]">Built from scratch with HashMap + Doubly Linked List. Click a key to access it, then insert D.</p>
            <div className="flex items-center gap-2">
              {lru.map((k, idx) => (
                <button
                  key={k}
                  type="button"
                  onClick={() => accessLru(k)}
                  className="flex-1 py-2.5 rounded-lg border border-[#6366F1]/40 bg-[#070A0F] font-mono text-sm hover:border-[#22D3EE]"
                >
                  {k} <span className="text-[10px] text-[#64748B]">{idx === 0 ? 'MRU' : idx === lru.length - 1 ? 'LRU' : ''}</span>
                </button>
              ))}
            </div>
            <div className="flex items-center justify-between">
              <div className="flex gap-2">
                <button type="button" onClick={() => insertLru('D')} className="px-3 py-1.5 rounded-lg bg-[#6366F1]/20 border border-[#6366F1]/50 text-[#A5B4FC] text-xs font-mono">
                  SET D
                </button>
                <button type="button" onClick={() => { setLru(['A', 'B', 'C']); setEvicted(null); }} className="px-3 py-1.5 rounded-lg border border-[#243041] text-xs">
                  Reset
                </button>
              </div>
              {evicted && <span className="text-xs font-mono text-[#F87171]">Evicted: {evicted}</span>}
            </div>
          </div>

          {/* Crash Recovery */}
          <div className="rounded-2xl border border-[#243041] bg-[#111827] p-6 space-y-4">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2 font-semibold"><HardDrive className="w-4 h-4 text-[#22D3EE]" /> Persistence & Crash Recovery</div>
              <span className="text-[10px] font-mono px-2 py-0.5 rounded bg-[#22C55E]/15 text-[#22C55E]">Available</span>
            </div>
            <div className="flex gap-1.5 text-xs">
              {([['memory', 'Memory Only'], ['snapshot', 'Snapshot'], ['aof', 'Snapshot + AOF']] as const).map(([id, label]) => (
                <button
                  key={id}
                  type="button"
                  onClick={() => { setMode(id); setCrashed(false); }}
                  className={`px-2.5 py-1 rounded-lg border ${mode === id ? 'border-[#22D3EE] bg-[#22D3EE]/15 text-[#67E8F9]' : 'border-[#243041] text-[#94A3B8]'}`}
                >
                  {label}
                </button>
              ))}
            </div>
            <div className="grid grid-cols-3 gap-2 font-mono text-[11px]">
              <div className={`p-2 rounded border ${crashed && mode === 'memory' ? 'border-[#EF4444] text-[#F87171]' : 'border-[#22C55E]/50 text-[#4ADE80]'}`}>
                k1 (Snapshot)<br />{crashed && mode === 'memory' ? 'LOST' : 'RECOVERED'}
              </div>
              <div className={`p-2 rounded border ${crashed && mode !== 'aof' ? 'border-[#EF4444] text-[#F87171]' : 'border-[#22C55E]/50 text-[#4ADE80]'}`}>
                k2 (AOF)<br />{crashed && mode !== 'aof' ? 'LOST' : 'RECOVERED'}
              </div>
              <div className={`p-2 rounded border ${crashed ? 'border-[#F59E0B] text-[#FBBF24]' : 'border-[#243041] text-[#94A3B8]'}`}>
                k3 (Unflushed)<br />{crashed ? 'AT RISK' : 'IN RAM'}
              </div>
            </div>
            <button type="button" onClick={() => setCrashed((v) => !v)} className="px-3 py-1.5 rounded-lg border border-[#EF4444]/40 bg-[#EF4444]/10 text-[#F87171] text-xs">
              {crashed ? 'Reset State' : 'Simulate Sudden Shutdown'}
            </button>
          </div>

          {/* Multi-DB */}
          <div className="rounded-2xl border border-[#243041] bg-[#111827] p-6 space-y-4">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2 font-semibold"><Database className="w-4 h-4 text-[#22C55E]" /> Isolated Multi-Database Namespaces</div>
              <span className="text-[10px] font-mono px-2 py-0.5 rounded bg-[#22C55E]/15 text-[#22C55E]">Available</span>
            </div>
            <p className="text-xs text-[#94A3B8]">Same key name (&quot;app&quot;) stores completely isolated values per database.</p>
            <div className="flex gap-2">
              {(['Analytics', 'Orders', 'Ecommerce'] as const).map((db) => (
                <button
                  key={db}
                  type="button"
                  onClick={() => setActiveDb(db)}
                  className={`px-3 py-1.5 rounded-lg text-xs font-mono border ${activeDb === db ? 'border-[#22C55E] bg-[#22C55E]/15 text-[#4ADE80]' : 'border-[#243041] text-[#94A3B8]'}`}
                >
                  {db}
                </button>
              ))}
            </div>
            <div className="rounded-xl bg-[#070A0F] border border-[#243041] p-4 font-mono text-xs">
              <div className="text-[#64748B]">USE {activeDb.toLowerCase()} &rarr; GET app</div>
              <div className="text-[#22C55E] mt-1">&quot;{dbValues[activeDb]}&quot;</div>
            </div>
          </div>
        </div>
      </div>
    </section>
  );
}
