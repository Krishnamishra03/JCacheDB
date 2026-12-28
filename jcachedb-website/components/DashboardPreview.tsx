'use client';

import { useState } from 'react';
import { AreaChart, Area, XAxis, YAxis, Tooltip, ResponsiveContainer } from 'recharts';
import { Activity, Database, HardDrive, Key, Terminal, Server, Maximize2, Minimize2 } from 'lucide-react';

const TABS = [
  { id: 'overview', label: 'Overview', icon: Activity },
  { id: 'databases', label: 'Databases', icon: Database },
  { id: 'keys', label: 'Key Browser', icon: Key },
  { id: 'terminal', label: 'Terminal', icon: Terminal },
  { id: 'backups', label: 'Backups', icon: HardDrive }
] as const;

type TabId = (typeof TABS)[number]['id'];

const DEMO_SERIES = [
  { t: '10:00', ops: 1200, mem: 42 },
  { t: '10:05', ops: 1850, mem: 48 },
  { t: '10:10', ops: 2300, mem: 55 },
  { t: '10:15', ops: 1980, mem: 53 },
  { t: '10:20', ops: 2940, mem: 64 },
  { t: '10:25', ops: 2710, mem: 61 }
];

export default function DashboardPreview() {
  const [tab, setTab] = useState<TabId>('overview');
  const [expanded, setExpanded] = useState(false);

  return (
    <section className="max-w-7xl mx-auto px-4 sm:px-6 py-20">
      <div className="text-center max-w-2xl mx-auto mb-10">
        <span className="text-xs font-mono uppercase tracking-wider text-[#22D3EE]">Product Preview • Demo Data</span>
        <h2 className="text-3xl sm:text-4xl font-bold mt-2">Your entire database, in one place.</h2>
      </div>

      <div className={`rounded-2xl border border-[#243041] bg-[#0C111B] shadow-2xl overflow-hidden transition-all ${expanded ? 'fixed inset-4 z-50 flex flex-col' : ''}`}>
        {/* Window Chrome */}
        <div className="h-11 px-4 border-b border-[#243041] bg-[#090D14] flex items-center justify-between">
          <div className="flex items-center gap-2">
            <span className="w-3 h-3 rounded-full bg-[#EF4444]/80" />
            <span className="w-3 h-3 rounded-full bg-[#F59E0B]/80" />
            <span className="w-3 h-3 rounded-full bg-[#22C55E]/80" />
            <span className="ml-3 text-xs font-mono text-[#94A3B8]">JCacheDB Desktop Preview — simulated demo data</span>
          </div>
          <button
            type="button"
            onClick={() => setExpanded((v) => !v)}
            aria-label="Toggle fullscreen preview"
            className="text-[#94A3B8] hover:text-[#F8FAFC] p-1"
          >
            {expanded ? <Minimize2 className="w-4 h-4" /> : <Maximize2 className="w-4 h-4" />}
          </button>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-12 flex-1 min-h-[380px]">
          {/* Sidebar */}
          <aside className="md:col-span-3 border-b md:border-b-0 md:border-r border-[#243041] bg-[#0F1520] p-3 space-y-1">
            <div className="px-2.5 py-2 mb-2 rounded-lg bg-[#151D2A] border border-[#243041] flex items-center justify-between text-xs">
              <span className="flex items-center gap-1.5 font-medium"><Server className="w-3.5 h-3.5 text-[#22C55E]" /> localhost:7379</span>
              <span className="text-[#22C55E] font-mono text-[10px]">ONLINE</span>
            </div>
            {TABS.map(({ id, label, icon: Icon }) => (
              <button
                key={id}
                type="button"
                onClick={() => setTab(id)}
                className={`w-full flex items-center gap-2.5 px-3 py-2 rounded-lg text-sm transition-colors ${
                  tab === id ? 'bg-[#6366F1]/20 text-[#A5B4FC] border border-[#6366F1]/40' : 'text-[#94A3B8] hover:bg-[#151D2A] hover:text-[#F8FAFC]'
                }`}
              >
                <Icon className="w-4 h-4" /> {label}
              </button>
            ))}
          </aside>

          {/* Main Panel */}
          <div className="md:col-span-9 p-5">
            {tab === 'overview' && (
              <div className="space-y-4">
                <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
                  {[
                    ['Total Keys', '12,480', 'Demo'],
                    ['Memory Used', '64 MB / 512 MB', 'Demo'],
                    ['Connected Clients', '18', 'Demo'],
                    ['Cache Hit Ratio', '94.2%', 'Demo']
                  ].map(([k, v, tag]) => (
                    <div key={k} className="rounded-xl border border-[#243041] bg-[#111827] p-3">
                      <div className="text-[11px] text-[#94A3B8] flex justify-between"><span>{k}</span><span className="text-[#22D3EE]">{tag}</span></div>
                      <div className="text-lg font-bold mt-1">{v}</div>
                    </div>
                  ))}
                </div>
                <div className="rounded-xl border border-[#243041] bg-[#111827] p-4 h-56">
                  <div className="text-xs text-[#94A3B8] mb-2">Operations per second (illustrative demo chart)</div>
                  <ResponsiveContainer width="100%" height="85%">
                    <AreaChart data={DEMO_SERIES}>
                      <XAxis dataKey="t" stroke="#64748B" fontSize={11} />
                      <YAxis stroke="#64748B" fontSize={11} />
                      <Tooltip contentStyle={{ background: '#0C111B', border: '1px solid #243041', fontSize: 12 }} />
                      <Area type="monotone" dataKey="ops" stroke="#6366F1" fill="#6366F1" fillOpacity={0.22} />
                    </AreaChart>
                  </ResponsiveContainer>
                </div>
              </div>
            )}

            {tab === 'databases' && (
              <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                {[
                  { name: 'myapp', keys: '4,210', mode: 'Snapshot + AOF' },
                  { name: 'rapid', keys: '3,890', mode: 'Snapshot' },
                  { name: 'default', keys: '4,380', mode: 'Memory Only' }
                ].map((db) => (
                  <div key={db.name} className="rounded-xl border border-[#243041] bg-[#111827] p-4 space-y-1.5">
                    <div className="font-mono font-semibold text-[#22D3EE]">{db.name}</div>
                    <div className="text-xs text-[#94A3B8]">Keys: <span className="text-[#F8FAFC]">{db.keys}</span> (demo)</div>
                    <div className="text-[11px] text-[#64748B]">{db.mode}</div>
                  </div>
                ))}
              </div>
            )}

            {tab === 'keys' && (
              <div className="rounded-xl border border-[#243041] overflow-hidden text-xs font-mono">
                <table className="w-full text-left">
                  <thead className="bg-[#151D2A] text-[#94A3B8]">
                    <tr><th className="p-2.5">Key</th><th className="p-2.5">Type</th><th className="p-2.5">TTL</th><th className="p-2.5">Value</th></tr>
                  </thead>
                  <tbody className="divide-y divide-[#243041]">
                    <tr><td className="p-2.5 text-[#22D3EE]">user:101</td><td className="p-2.5">string</td><td className="p-2.5">-1</td><td className="p-2.5">&quot;Alex&quot;</td></tr>
                    <tr><td className="p-2.5 text-[#22D3EE]">otp:9876</td><td className="p-2.5">string</td><td className="p-2.5 text-[#F59E0B]">42s</td><td className="p-2.5">&quot;458921&quot;</td></tr>
                    <tr><td className="p-2.5 text-[#22D3EE]">leaderboard</td><td className="p-2.5">zset</td><td className="p-2.5">-1</td><td className="p-2.5">alice, charlie, bob</td></tr>
                  </tbody>
                </table>
              </div>
            )}

            {tab === 'terminal' && (
              <div className="rounded-xl border border-[#243041] bg-[#070A0F] p-4 font-mono text-xs space-y-2 h-64">
                <div><span className="text-[#6366F1]">myapp&gt;</span> SET name Alex</div>
                <div className="text-[#22C55E]">OK</div>
                <div><span className="text-[#6366F1]">myapp&gt;</span> GET name</div>
                <div>&quot;Alex&quot;</div>
                <div><span className="text-[#6366F1]">myapp&gt;</span> INCR visitors</div>
                <div className="text-[#22D3EE]">(integer) 101</div>
                <div className="text-[#64748B] pt-2">Try the full interactive terminal in the Playground section below.</div>
              </div>
            )}

            {tab === 'backups' && (
              <div className="space-y-2.5 text-xs font-mono">
                {[
                  ['myapp_2026-12-28_10-30-00.jdbbackup', 'GZIP + CRC32', 'Verified (demo)'],
                  ['rapid_2026-12-28_11-00-00.jdbbackup', 'GZIP + CRC32', 'Verified (demo)']
                ].map(([file, fmt, status]) => (
                  <div key={file} className="rounded-xl border border-[#243041] bg-[#111827] p-3 flex flex-wrap justify-between gap-2">
                    <span className="text-[#F8FAFC]">{file}</span>
                    <span className="text-[#94A3B8]">{fmt}</span>
                    <span className="text-[#22C55E]">{status}</span>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      </div>
    </section>
  );
}
