'use client';

import { motion } from 'framer-motion';
import { ArrowRight, CheckCircle2, Sparkles } from 'lucide-react';
import DatabaseScene from './DatabaseScene';

const REAL_STATS = [
  { value: '12', label: 'Maven Modules' },
  { value: '68/68', label: 'Tests Passing' },
  { value: '1.79M/s', label: 'SET (In-Mem)*' },
  { value: '4.28M/s', label: 'GET (In-Mem)*' }
];

export default function Hero() {
  return (
    <section className="relative tech-grid border-b border-[#243041]/60 overflow-hidden">
      <div className="absolute -top-24 -right-24 w-[520px] h-[520px] rounded-full bg-[#6366F1]/15 blur-[110px] pointer-events-none" />
      <div className="absolute top-40 left-1/3 w-[380px] h-[380px] rounded-full bg-[#22D3EE]/10 blur-[120px] pointer-events-none" />

      <div className="max-w-7xl mx-auto px-4 sm:px-6 py-16 lg:py-24 grid grid-cols-1 lg:grid-cols-12 gap-12 items-center relative">
        <motion.div
          initial={{ opacity: 0, y: 18 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.55 }}
          className="lg:col-span-6 space-y-6"
        >
          <div className="inline-flex items-center gap-2 px-3.5 py-1.5 rounded-full border border-[#6366F1]/40 bg-[#6366F1]/10 text-xs font-medium text-[#C7D2FE] backdrop-blur">
            <span className="w-1.5 h-1.5 rounded-full bg-[#22C55E] animate-pulse" />
            <Sparkles className="w-3.5 h-3.5 text-[#22D3EE]" />
            Built with Java 21 • Offline-first • Self-hosted
          </div>

          <h1 className="text-4xl sm:text-5xl lg:text-[62px] font-bold tracking-[-0.03em] leading-[1.06]">
            Your Database.
            <br />
            <span className="bg-gradient-to-r from-[#818CF8] via-[#6366F1] to-[#3B82F6] bg-clip-text text-transparent">
              Your Machine.
            </span>
            <br />
            <span className="bg-gradient-to-r from-[#22D3EE] to-[#22C55E] bg-clip-text text-transparent">
              Your Control.
            </span>
          </h1>

          <p className="text-base sm:text-lg text-[#94A3B8] max-w-xl leading-relaxed">
            Store, retrieve and manage data locally with a lightweight Java-powered in-memory key-value
            database engine. Automate expiration, create CRC32 backups and connect your apps — zero cloud required.
          </p>

          <div className="flex flex-wrap gap-3 pt-1">
            <a
              href="#playground"
              className="px-6 py-3 rounded-xl bg-[#6366F1] hover:bg-[#5558E6] text-white font-medium text-sm inline-flex items-center gap-2 transition-all glow-indigo hover:-translate-y-0.5"
            >
              Try Interactive Demo <ArrowRight className="w-4 h-4" />
            </a>
            <a
              href="#how-it-works"
              className="px-6 py-3 rounded-xl border border-[#243041] bg-[#111827]/90 hover:bg-[#151D2A] hover:border-[#3B4C66] text-[#F8FAFC] font-medium text-sm transition-all"
            >
              Explore How It Works
            </a>
          </div>

          <div className="grid grid-cols-2 gap-2.5 pt-1 text-xs text-[#94A3B8] max-w-md">
            {[
              'No cloud account required',
              'Works offline after install',
              'Local data storage',
              'Embedded & server modes'
            ].map((item) => (
              <div key={item} className="flex items-center gap-1.5">
                <CheckCircle2 className="w-3.5 h-3.5 text-[#22C55E] shrink-0" />
                <span>{item}</span>
              </div>
            ))}
          </div>

          {/* Verified Stats Strip */}
          <div className="grid grid-cols-4 gap-3 pt-4 border-t border-[#243041]/70 max-w-lg">
            {REAL_STATS.map((s) => (
              <div key={s.label}>
                <div className="text-lg sm:text-xl font-bold font-mono text-[#F8FAFC]">{s.value}</div>
                <div className="text-[10px] text-[#64748B]">{s.label}</div>
              </div>
            ))}
          </div>
          <p className="text-[10px] text-[#64748B]">
            *Measured via BenchmarkRunner (Windows 11, Java 21.0.12.1, 16 CPUs, 100k ops, 128B values).
          </p>
        </motion.div>

        <motion.div
          initial={{ opacity: 0, scale: 0.96 }}
          animate={{ opacity: 1, scale: 1 }}
          transition={{ duration: 0.6, delay: 0.1 }}
          className="lg:col-span-6 relative"
        >
          <DatabaseScene />
        </motion.div>
      </div>
    </section>
  );
}
