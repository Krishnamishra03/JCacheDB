'use client';

import { useState } from 'react';
import { Zap, Database, Trash2, Send } from 'lucide-react';

export default function CacheSimulator() {
  const [cacheEnabled, setCacheEnabled] = useState(true);
  const [cached, setCached] = useState(false);
  const [total, setTotal] = useState(0);
  const [hits, setHits] = useState(0);
  const [misses, setMisses] = useState(0);
  const [dbQueries, setDbQueries] = useState(0);
  const [lastMode, setLastMode] = useState<'hit' | 'miss' | 'bypass' | null>(null);

  const sendRequests = (count: number) => {
    let isCached = cached;
    let h = hits;
    let m = misses;
    let q = dbQueries;
    let mode: 'hit' | 'miss' | 'bypass' = 'bypass';

    for (let i = 0; i < count; i++) {
      if (!cacheEnabled) {
        q++;
        mode = 'bypass';
      } else if (isCached) {
        h++;
        mode = 'hit';
      } else {
        m++;
        q++;
        isCached = true;
        mode = 'miss';
      }
    }
    setTotal((t) => t + count);
    setHits(h);
    setMisses(m);
    setDbQueries(q);
    setCached(isCached);
    setLastMode(mode);
  };

  const reset = () => {
    setCached(false);
    setTotal(0);
    setHits(0);
    setMisses(0);
    setDbQueries(0);
    setLastMode(null);
  };

  const hitRatio = total === 0 ? 0 : Math.round((hits / total) * 100);

  return (
    <section id="how-it-works" className="border-y border-[#243041]/60 bg-[#0C111B]/50 py-20">
      <div className="max-w-7xl mx-auto px-4 sm:px-6">
        <div className="text-center max-w-2xl mx-auto mb-10">
          <span className="text-xs font-mono uppercase tracking-wider text-[#6366F1]">Illustrative Simulation</span>
          <h2 className="text-3xl sm:text-4xl font-bold mt-2">Why does your application need a cache?</h2>
          <p className="text-sm text-[#94A3B8] mt-2">Send repeated requests and watch how JCacheDB cuts redundant primary database queries.</p>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 gap-6 mb-6">
          <div className="rounded-2xl border border-[#EF4444]/30 bg-[#111827] p-6 space-y-3">
            <div className="flex items-center gap-2 font-semibold text-[#F87171]">
              <Database className="w-4 h-4" /> Without JCacheDB
            </div>
            <div className="font-mono text-xs bg-[#070A0F] border border-[#243041] rounded-xl p-4 space-y-2 text-[#CBD5E1]">
              <div>User Request → App Server → Primary DB</div>
              <div className="text-[#F87171]">Every single request hits the primary database.</div>
            </div>
          </div>

          <div className="rounded-2xl border border-[#22C55E]/30 bg-[#111827] p-6 space-y-3">
            <div className="flex items-center gap-2 font-semibold text-[#4ADE80]">
              <Zap className="w-4 h-4" /> With JCacheDB
            </div>
            <div className="font-mono text-xs bg-[#070A0F] border border-[#243041] rounded-xl p-4 space-y-2 text-[#CBD5E1]">
              <div>User Request → App Server → JCacheDB ({cached ? 'WARM' : 'COLD'})</div>
              <div className={lastMode === 'hit' ? 'text-[#22C55E]' : 'text-[#22D3EE]'}>
                {lastMode === 'hit'
                  ? 'Cache HIT — returned directly from RAM!'
                  : lastMode === 'miss'
                  ? 'Cache MISS — fetched from Primary DB & cached in RAM.'
                  : lastMode === 'bypass'
                  ? 'Cache disabled — routed straight to Primary DB.'
                  : 'First request populates cache; repeated requests hit RAM.'}
              </div>
            </div>
          </div>
        </div>

        <div className="flex flex-wrap items-center justify-center gap-2.5 mb-6">
          <button type="button" onClick={() => sendRequests(1)} className="px-4 py-2 rounded-lg bg-[#6366F1] hover:bg-[#5558E6] text-white text-sm font-medium inline-flex items-center gap-1.5">
            <Send className="w-3.5 h-3.5" /> Send Request
          </button>
          <button type="button" onClick={() => sendRequests(10)} className="px-4 py-2 rounded-lg border border-[#6366F1]/50 bg-[#6366F1]/10 text-[#A5B4FC] text-sm font-medium">
            Send 10 Requests
          </button>
          <button type="button" onClick={() => { setCached(false); setLastMode(null); }} className="px-4 py-2 rounded-lg border border-[#243041] bg-[#111827] text-sm inline-flex items-center gap-1.5">
            <Trash2 className="w-3.5 h-3.5" /> Clear Cache
          </button>
          <button type="button" onClick={() => setCacheEnabled((v) => !v)} className="px-4 py-2 rounded-lg border border-[#243041] bg-[#111827] text-sm">
            {cacheEnabled ? 'Disable Cache' : 'Enable Cache'}
          </button>
          <button type="button" onClick={reset} className="px-3 py-2 rounded-lg text-xs text-[#94A3B8] hover:text-[#F8FAFC]">
            Reset
          </button>
        </div>

        <div className="grid grid-cols-2 sm:grid-cols-5 gap-3 max-w-4xl mx-auto">
          {[
            ['Total Requests', total, 'text-[#F8FAFC]'],
            ['Cache Hits', hits, 'text-[#22C55E]'],
            ['Cache Misses', misses, 'text-[#F59E0B]'],
            ['Primary DB Queries', dbQueries, 'text-[#EF4444]'],
            ['Hit Ratio', `${hitRatio}%`, 'text-[#22D3EE]']
          ].map(([label, val, cls]) => (
            <div key={String(label)} className="rounded-xl border border-[#243041] bg-[#111827] p-3 text-center">
              <div className="text-[11px] text-[#94A3B8]">{label}</div>
              <div className={`text-2xl font-bold font-mono mt-1 ${cls}`}>{val}</div>
            </div>
          ))}
        </div>
      </div>
    </section>
  );
}
