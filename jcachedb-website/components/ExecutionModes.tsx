'use client';

import { useState } from 'react';
import { Layers, Laptop, Wifi, Box } from 'lucide-react';

const MODES = [
  {
    id: 'embedded',
    label: 'Embedded Mode',
    icon: Layers,
    badge: 'Zero Server • Zero TCP',
    summary: 'Embed JCacheDB directly inside any Java app with OS-level file locking and automatic snapshots.',
    bestFor: 'Desktop apps, offline tools, local Java services',
    code: `try (JCacheDB db = JCacheDB.open("./myapp")) {
    db.set("name", "Alex");
    System.out.println(db.get("name"));
}`
  },
  {
    id: 'local',
    label: 'Local Server',
    icon: Laptop,
    badge: '127.0.0.1:7379',
    summary: 'Run a standalone Java 21 Virtual Threads TCP server serving local apps, CLI, and Admin Dashboard.',
    bestFor: 'Local backend development, caching, testing',
    code: `java -cp "jcachedb-server/target/*;jcachedb-core/target/*" \\
  io.jcachedb.server.ServerMain 127.0.0.1 7379`
  },
  {
    id: 'lan',
    label: 'LAN Mode',
    icon: Wifi,
    badge: 'Auth + Firewall Required',
    summary: 'Explicitly expose JCacheDB to authorized computers on a private office or lab Wi-Fi network.',
    bestFor: 'College labs, offices, internal tools',
    code: `# Disabled by default — configure PBKDF2 Auth & TLS first
New-NetFirewallRule -DisplayName "JCacheDB LAN" \\
  -Direction Inbound -Protocol TCP -LocalPort 7379 -Action Allow`
  },
  {
    id: 'docker',
    label: 'Docker Mode',
    icon: Box,
    badge: 'Compose Ready',
    summary: 'Run Primary + 2 Replicas + Prometheus + Grafana with persistent volumes and non-root containers.',
    bestFor: 'Self-hosted deployments, reproducible environments',
    code: `docker compose up --build -d`
  }
] as const;

export default function ExecutionModes() {
  const [active, setActive] = useState<(typeof MODES)[number]['id']>('embedded');
  const current = MODES.find((m) => m.id === active) ?? MODES[0];

  return (
    <section id="modes" className="max-w-7xl mx-auto px-4 sm:px-6 py-20">
      <div className="text-center max-w-2xl mx-auto mb-10">
        <span className="text-xs font-mono uppercase tracking-wider text-[#6366F1]">Flexible Deployment</span>
        <h2 className="text-3xl sm:text-4xl font-bold mt-2">One database engine. Four ways to run it.</h2>
      </div>

      <div className="grid grid-cols-2 md:grid-cols-4 gap-3 mb-6">
        {MODES.map(({ id, label, icon: Icon }) => (
          <button
            key={id}
            type="button"
            onClick={() => setActive(id)}
            className={`p-4 rounded-xl border text-left transition-all flex items-center gap-3 ${
              active === id
                ? 'glass-card border-[#6366F1] text-[#F8FAFC] glow-indigo'
                : 'border-[#243041] bg-[#0C111B] text-[#94A3B8] hover:border-[#3B4C66] hover:text-[#F8FAFC]'
            }`}
          >
            <Icon className={`w-5 h-5 shrink-0 ${active === id ? 'text-[#22D3EE]' : 'text-[#64748B]'}`} />
            <span className="text-sm font-medium">{label}</span>
          </button>
        ))}
      </div>

      <div className="glass-card rounded-2xl border border-[#243041] p-6 sm:p-8 grid grid-cols-1 lg:grid-cols-12 gap-6 items-center">
        <div className="lg:col-span-5 space-y-3">
          <span className="text-[11px] font-mono px-2.5 py-1 rounded-full bg-[#22D3EE]/15 text-[#22D3EE] border border-[#22D3EE]/30">
            {current.badge}
          </span>
          <h3 className="text-2xl font-bold">{current.label}</h3>
          <p className="text-sm text-[#94A3B8] leading-relaxed">{current.summary}</p>
          <p className="text-xs text-[#64748B]"><strong className="text-[#CBD5E1]">Best for:</strong> {current.bestFor}</p>
        </div>
        <div className="lg:col-span-7">
          <pre className="rounded-xl bg-[#070A0F] border border-[#243041] p-5 text-xs sm:text-sm font-mono text-[#E2E8F0] overflow-x-auto leading-relaxed">
            <code>{current.code}</code>
          </pre>
        </div>
      </div>
    </section>
  );
}
