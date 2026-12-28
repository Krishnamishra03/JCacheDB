'use client';

import { useState } from 'react';
import { CloudOff, Download, Laptop, Search, ChevronDown, Gauge } from 'lucide-react';

const FAQS = [
  ['What is JCacheDB?', 'An offline-first, Redis-inspired in-memory key-value database built from scratch in Java 21 with zero external DB or caching library dependencies.'],
  ['Does it work without internet?', 'Yes. Embedded mode, local TCP server, Admin API, CLI, and the packaged Windows app-image all operate completely offline.'],
  ['Will my data survive a restart?', 'Yes when using Snapshot or Snapshot + AOF persistence, or JCacheDB.open("./dir") embedded mode (CRC32-verified binary format).'],
  ['Can I use Python or Node.js?', 'Yes. Zero-dependency Python (clients/python/jcachedb.py) and Node.js (clients/nodejs/jcachedb.js) SDKs are included and live-tested over TCP.'],
  ['Is JCacheDB production-ready?', 'Not yet for public internet production. It is rock-solid for learning, local tools, and demos; TLS transport and signed installers remain future work.'],
  ['How fast is it?', 'Verified local in-memory benchmark (Windows 11, Java 21.0.12.1, 16 CPUs, 128B values, 100k ops): SET 1,789,889 ops/sec (p99 0.80 us), GET 4,282,509 ops/sec (p99 0.60 us).']
];

export default function UseCasesAndFaq() {
  const [offline, setOffline] = useState(false);
  const [weatherRuns, setWeatherRuns] = useState(0);
  const [query, setQuery] = useState('');
  const [openFaq, setOpenFaq] = useState<number | null>(0);

  const filteredFaqs = FAQS.filter(([q, a]) => (q + a).toLowerCase().includes(query.toLowerCase()));

  return (
    <>
      {/* Use Case + Real Benchmark */}
      <section id="use-cases" className="border-t border-[#243041]/60 bg-[#0C111B]/40 py-20">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 grid grid-cols-1 lg:grid-cols-2 gap-6">
          {/* Weather API Simulation */}
          <div className="rounded-2xl border border-[#243041] bg-[#111827] p-6 space-y-4">
            <span className="text-[10px] font-mono uppercase text-[#22D3EE]">Use Case Simulation</span>
            <h3 className="text-xl font-bold">Weather API Caching (Indore)</h3>
            <p className="text-xs text-[#94A3B8]">Simulates 100 sequential requests within one TTL window: only the first misses and hits the external API.</p>
            <button
              type="button"
              onClick={() => setWeatherRuns((r) => r + 100)}
              className="px-4 py-2 rounded-lg bg-[#6366F1] hover:bg-[#5558E6] text-white text-xs font-medium"
            >
              Simulate 100 Weather Requests
            </button>
            <div className="grid grid-cols-3 gap-2 text-center font-mono text-xs">
              <div className="p-3 rounded-lg bg-[#070A0F] border border-[#243041]">
                <div className="text-[#94A3B8]">Requests</div>
                <div className="text-lg font-bold">{weatherRuns}</div>
              </div>
              <div className="p-3 rounded-lg bg-[#070A0F] border border-[#243041]">
                <div className="text-[#94A3B8]">API Calls</div>
                <div className="text-lg font-bold text-[#F59E0B]">{weatherRuns === 0 ? 0 : 1}</div>
              </div>
              <div className="p-3 rounded-lg bg-[#070A0F] border border-[#243041]">
                <div className="text-[#94A3B8]">Cache Hits</div>
                <div className="text-lg font-bold text-[#22C55E]">{weatherRuns === 0 ? 0 : weatherRuns - 1}</div>
              </div>
            </div>
          </div>

          {/* Verified Real Benchmark */}
          <div className="rounded-2xl border border-[#22C55E]/30 bg-[#111827] p-6 space-y-4">
            <div className="flex items-center gap-2 text-[10px] font-mono uppercase text-[#22C55E]">
              <Gauge className="w-3.5 h-3.5" /> Verified Local Benchmark (In-Memory)
            </div>
            <h3 className="text-xl font-bold">Measured Performance</h3>
            <p className="text-xs text-[#94A3B8]">Windows 11 (amd64) • Java 21.0.12.1 • 16 CPUs • 100,000 ops • 128-byte payload • BenchmarkRunner</p>
            <div className="grid grid-cols-2 gap-3 font-mono text-xs">
              <div className="p-3.5 rounded-xl bg-[#070A0F] border border-[#243041]">
                <div className="text-[#94A3B8]">SET Throughput</div>
                <div className="text-xl font-bold text-[#6366F1] mt-1">1,789,889/s</div>
                <div className="text-[10px] text-[#64748B] mt-1">p50: 0.20 µs • p99: 0.80 µs</div>
              </div>
              <div className="p-3.5 rounded-xl bg-[#070A0F] border border-[#243041]">
                <div className="text-[#94A3B8]">GET Throughput</div>
                <div className="text-xl font-bold text-[#22D3EE] mt-1">4,282,509/s</div>
                <div className="text-[10px] text-[#64748B] mt-1">p50: 0.10 µs • p99: 0.60 µs</div>
              </div>
            </div>
          </div>
        </div>

        {/* Local vs Cloud Toggle */}
        <div className="max-w-3xl mx-auto mt-10 px-4 sm:px-6">
          <div className="rounded-2xl border border-[#243041] bg-[#111827] p-6 text-center space-y-4">
            <h3 className="text-lg font-semibold">Local vs Cloud — Test Offline Resilience</h3>
            <button
              type="button"
              onClick={() => setOffline((v) => !v)}
              className={`px-4 py-2 rounded-lg text-xs font-medium inline-flex items-center gap-2 border ${
                offline ? 'border-[#F59E0B] bg-[#F59E0B]/15 text-[#FBBF24]' : 'border-[#243041] bg-[#070A0F] text-[#F8FAFC]'
              }`}
            >
              <CloudOff className="w-4 h-4" /> {offline ? 'Internet Disabled (Offline Mode)' : 'Simulate Internet Disconnect'}
            </button>
            <div className="grid grid-cols-2 gap-3 text-xs font-mono">
              <div className="p-3 rounded-lg border border-[#22C55E]/40 bg-[#070A0F]">
                <div className="flex items-center justify-center gap-1.5 text-[#22C55E]"><Laptop className="w-3.5 h-3.5" /> Local JCacheDB</div>
                <div className="mt-1 text-[#4ADE80]">ONLINE & WORKING</div>
              </div>
              <div className={`p-3 rounded-lg border bg-[#070A0F] ${offline ? 'border-[#EF4444]/50' : 'border-[#243041]'}`}>
                <div className="text-[#94A3B8]">Typical Cloud DB</div>
                <div className={`mt-1 ${offline ? 'text-[#EF4444]' : 'text-[#22D3EE]'}`}>
                  {offline ? 'UNREACHABLE' : 'CONNECTED'}
                </div>
              </div>
            </div>
          </div>
        </div>
      </section>

      {/* Downloads */}
      <section id="downloads" className="max-w-7xl mx-auto px-4 sm:px-6 py-20">
        <div className="text-center max-w-2xl mx-auto mb-10">
          <span className="text-xs font-mono uppercase tracking-wider text-[#22C55E]">Local Artifacts</span>
          <h2 className="text-3xl sm:text-4xl font-bold mt-2">Get JCacheDB on your machine.</h2>
          <p className="text-xs text-[#94A3B8] mt-2">No broken download links — only verified build statuses are listed below.</p>
        </div>
        <div className="grid grid-cols-1 md:grid-cols-3 gap-5">
          {[
            { name: 'Windows App-Image (JCacheDB.exe)', status: 'Built Locally', desc: 'Bundled Java 21 runtime via jpackage at installers/windows/JCacheDB/JCacheDB.exe.' },
            { name: 'Java Server & Embedded JARs', status: 'Built Locally', desc: 'Compile all 12 Maven modules with mvn clean package (68/68 tests passing).' },
            { name: 'Signed .msi / .deb / .dmg', status: 'Planned', desc: 'Requires WiX Toolset / Linux / macOS build hosts. Script provided in scripts/package-windows.ps1.' }
          ].map((item) => (
            <div key={item.name} className="rounded-2xl border border-[#243041] bg-[#111827] p-5 space-y-2.5">
              <div className="flex items-center justify-between">
                <Download className="w-5 h-5 text-[#6366F1]" />
                <span className={`text-[10px] font-mono px-2 py-0.5 rounded ${item.status === 'Built Locally' ? 'bg-[#22C55E]/15 text-[#22C55E]' : 'bg-[#F59E0B]/15 text-[#FBBF24]'}`}>
                  {item.status}
                </span>
              </div>
              <div className="font-semibold text-sm">{item.name}</div>
              <p className="text-xs text-[#94A3B8]">{item.desc}</p>
            </div>
          ))}
        </div>
      </section>

      {/* FAQ */}
      <section id="faq" className="border-t border-[#243041]/60 bg-[#0C111B]/40 py-20">
        <div className="max-w-3xl mx-auto px-4 sm:px-6 space-y-5">
          <h2 className="text-3xl font-bold text-center">Frequently Asked Questions</h2>
          <div className="relative">
            <Search className="w-4 h-4 text-[#64748B] absolute left-3 top-1/2 -translate-y-1/2" />
            <input
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search FAQ..."
              className="w-full pl-9 pr-4 py-2.5 rounded-xl bg-[#111827] border border-[#243041] text-sm focus:outline-none focus:border-[#6366F1]"
            />
          </div>
          <div className="space-y-2.5">
            {filteredFaqs.map(([q, a], idx) => (
              <div key={q} className="rounded-xl border border-[#243041] bg-[#111827] overflow-hidden">
                <button
                  type="button"
                  onClick={() => setOpenFaq(openFaq === idx ? null : idx)}
                  className="w-full px-4 py-3.5 text-left flex items-center justify-between text-sm font-medium"
                >
                  <span>{q}</span>
                  <ChevronDown className={`w-4 h-4 text-[#94A3B8] transition-transform ${openFaq === idx ? 'rotate-180' : ''}`} />
                </button>
                {openFaq === idx && <div className="px-4 pb-4 text-xs text-[#94A3B8] leading-relaxed">{a}</div>}
              </div>
            ))}
          </div>
        </div>
      </section>
    </>
  );
}
