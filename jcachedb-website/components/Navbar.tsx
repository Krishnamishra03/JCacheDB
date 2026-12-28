'use client';

import { useState } from 'react';
import { Database, Menu, Moon, Sun, X, ChevronDown, HardDrive, Terminal, Cpu, Shield, Server, Layers } from 'lucide-react';

const MEGA_ITEMS = [
  { icon: Cpu, name: 'Database Engine', desc: 'Java 21 ConcurrentHashMap core', href: '#how-it-works' },
  { icon: Layers, name: 'Embedded Mode', desc: 'Zero-server local library', href: '#modes' },
  { icon: Server, name: 'Local & LAN Server', desc: 'Virtual threads TCP on 7379', href: '#modes' },
  { icon: Terminal, name: 'Interactive Playground', desc: 'Run commands in browser', href: '#playground' },
  { icon: HardDrive, name: 'Backup & Recovery', desc: 'Snapshots, AOF & CRC32', href: '#features' },
  { icon: Shield, name: 'Auth & RBAC', desc: 'PBKDF2 hashes & roles', href: '#features' }
];

export default function Navbar() {
  const [mobileOpen, setMobileOpen] = useState(false);
  const [megaOpen, setMegaOpen] = useState(false);
  const [light, setLight] = useState(false);

  const toggleTheme = () => {
    const next = !light;
    setLight(next);
    const root = document.documentElement;
    if (next) {
      root.classList.add('light-mode');
    } else {
      root.classList.remove('light-mode');
    }
  };

  return (
    <header className="sticky top-0 z-50 border-b border-[#243041]/80 bg-[#070A0F]/85 backdrop-blur-xl">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 h-16 flex items-center justify-between">
        <a href="#" className="flex items-center gap-2.5 group">
          <div className="w-8 h-8 rounded-lg bg-[#6366F1]/20 border border-[#6366F1]/50 flex items-center justify-center">
            <Database className="w-4 h-4 text-[#6366F1]" />
          </div>
          <span className="font-semibold tracking-tight text-lg text-[#F8FAFC]">JCacheDB</span>
        </a>

        <nav className="hidden md:flex items-center gap-6 text-sm text-[#94A3B8]">
          <div className="relative" onMouseEnter={() => setMegaOpen(true)} onMouseLeave={() => setMegaOpen(false)}>
            <button
              type="button"
              onClick={() => setMegaOpen((v) => !v)}
              className="flex items-center gap-1 hover:text-[#F8FAFC] transition-colors py-2"
            >
              Product <ChevronDown className="w-3.5 h-3.5" />
            </button>
            {megaOpen && (
              <div className="absolute left-0 top-full w-[420px] rounded-xl border border-[#243041] bg-[#0C111B] p-3 shadow-2xl grid grid-cols-2 gap-2">
                {MEGA_ITEMS.map(({ icon: Icon, name, desc, href }) => (
                  <a
                    key={name}
                    href={href}
                    onClick={() => setMegaOpen(false)}
                    className="p-2.5 rounded-lg hover:bg-[#151D2A] transition-colors flex items-start gap-2.5"
                  >
                    <Icon className="w-4 h-4 text-[#22D3EE] mt-0.5 shrink-0" />
                    <div>
                      <div className="text-xs font-medium text-[#F8FAFC]">{name}</div>
                      <div className="text-[11px] text-[#94A3B8]">{desc}</div>
                    </div>
                  </a>
                ))}
              </div>
            )}
          </div>
          <a href="#features" className="hover:text-[#F8FAFC] transition-colors">Features</a>
          <a href="#how-it-works" className="hover:text-[#F8FAFC] transition-colors">How It Works</a>
          <a href="#use-cases" className="hover:text-[#F8FAFC] transition-colors">Use Cases</a>
          <a href="#developers" className="hover:text-[#F8FAFC] transition-colors">Developers</a>
          <a href="#downloads" className="hover:text-[#F8FAFC] transition-colors">Downloads</a>
        </nav>

        <div className="hidden md:flex items-center gap-2.5">
          <button
            type="button"
            onClick={toggleTheme}
            aria-label="Toggle theme"
            className="p-2 rounded-lg border border-[#243041] text-[#94A3B8] hover:text-[#F8FAFC] hover:bg-[#151D2A] transition-colors"
          >
            {light ? <Moon className="w-4 h-4" /> : <Sun className="w-4 h-4" />}
          </button>
          <a
            href="#playground"
            className="px-4 py-2 rounded-lg bg-[#6366F1] hover:bg-[#5558E6] text-white text-sm font-medium transition-colors"
          >
            Try Interactive Demo
          </a>
        </div>

        <button
          type="button"
          className="md:hidden p-2 rounded-lg border border-[#243041] text-[#F8FAFC]"
          aria-label="Toggle menu"
          onClick={() => setMobileOpen((v) => !v)}
        >
          {mobileOpen ? <X className="w-5 h-5" /> : <Menu className="w-5 h-5" />}
        </button>
      </div>

      {mobileOpen && (
        <div className="md:hidden border-t border-[#243041] bg-[#0C111B] px-4 py-4 space-y-3 text-sm">
          {['Features', 'How It Works', 'Use Cases', 'Developers', 'Downloads', 'FAQ'].map((item) => (
            <a
              key={item}
              href={`#${item.toLowerCase().replace(/\s+/g, '-')}`}
              onClick={() => setMobileOpen(false)}
              className="block text-[#94A3B8] hover:text-[#F8FAFC]"
            >
              {item}
            </a>
          ))}
          <a
            href="#playground"
            onClick={() => setMobileOpen(false)}
            className="block text-center px-4 py-2 rounded-lg bg-[#6366F1] text-white font-medium"
          >
            Try Interactive Demo
          </a>
        </div>
      )}
    </header>
  );
}
