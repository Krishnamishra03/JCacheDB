'use client';

import { useEffect, useState } from 'react';
import { motion, AnimatePresence } from 'framer-motion';
import { Play, Pause, RotateCcw, ArrowDown, ArrowUp, Cpu, HardDrive, Layers } from 'lucide-react';

type LayerId = 'apps' | 'engine' | 'ram' | 'ssd' | null;

const TOOLTIPS: Record<Exclude<LayerId, null>, { title: string; body: string }> = {
  apps: { title: 'Connected Applications', body: 'Connect using Java, Python, Node.js SDKs or TCP protocol.' },
  engine: { title: 'JCacheDB Engine', body: 'Processes commands, TTL expiration, eviction and manages stored data.' },
  ram: { title: 'In-Memory RAM Layer', body: 'Stores active key-value data for ultra-fast access.' },
  ssd: { title: 'Local SSD Persistence', body: 'Stores CRC32 binary snapshots and AOF operation logs for recovery.' }
};

interface Packet {
  id: number;
  kind: 'GET' | 'SET';
  label: string;
}

export default function DatabaseScene() {
  const [playing, setPlaying] = useState(true);
  const [hovered, setHovered] = useState<LayerId>(null);
  const [packets, setPackets] = useState<Packet[]>([]);
  const [counter, setCounter] = useState(1);

  const emitPacket = (kind: 'GET' | 'SET') => {
    const id = Date.now() + Math.random();
    const label = kind === 'SET' ? `SET user:${counter} Alex` : `GET user:${Math.max(1, counter - 1)}`;
    if (kind === 'SET') setCounter((c) => c + 1);
    setPackets((prev) => [...prev.slice(-4), { id, kind, label }]);
  };

  useEffect(() => {
    if (!playing) return;
    const t = setInterval(() => emitPacket(Math.random() > 0.45 ? 'GET' : 'SET'), 1900);
    return () => clearInterval(t);
  }, [playing, counter]);

  return (
    <div className="rounded-2xl border border-[#243041] bg-[#0C111B]/90 p-5 shadow-2xl relative overflow-hidden">
      <div className="flex items-center justify-between mb-4">
        <div className="flex items-center gap-2 text-xs font-mono text-[#94A3B8]">
          <span className={`w-2 h-2 rounded-full ${playing ? 'bg-[#22C55E]' : 'bg-[#F59E0B]'}`} />
          <span>Interactive Engine Flow</span>
        </div>
        <div className="flex items-center gap-1.5">
          <button
            type="button"
            onClick={() => setPlaying((p) => !p)}
            className="px-2.5 py-1 rounded-md border border-[#243041] bg-[#111827] hover:bg-[#151D2A] text-xs flex items-center gap-1"
          >
            {playing ? <Pause className="w-3 h-3" /> : <Play className="w-3 h-3" />}
            {playing ? 'Pause' : 'Play'}
          </button>
          <button
            type="button"
            onClick={() => emitPacket('GET')}
            className="px-2.5 py-1 rounded-md border border-[#22D3EE]/40 bg-[#22D3EE]/10 text-[#22D3EE] text-xs font-mono flex items-center gap-1 hover:bg-[#22D3EE]/20"
          >
            <ArrowUp className="w-3 h-3" /> GET
          </button>
          <button
            type="button"
            onClick={() => emitPacket('SET')}
            className="px-2.5 py-1 rounded-md border border-[#6366F1]/40 bg-[#6366F1]/10 text-[#A5B4FC] text-xs font-mono flex items-center gap-1 hover:bg-[#6366F1]/20"
          >
            <ArrowDown className="w-3 h-3" /> SET
          </button>
          <button
            type="button"
            aria-label="Restart simulation"
            onClick={() => { setPackets([]); setCounter(1); setPlaying(true); }}
            className="p-1.5 rounded-md border border-[#243041] bg-[#111827] hover:bg-[#151D2A] text-[#94A3B8]"
          >
            <RotateCcw className="w-3 h-3" />
          </button>
        </div>
      </div>

      {/* Stacked Interactive Architecture */}
      <div className="space-y-3 relative py-1">
        {/* Apps Row */}
        <div
          onMouseEnter={() => setHovered('apps')}
          onMouseLeave={() => setHovered(null)}
          className="grid grid-cols-3 gap-2.5 cursor-pointer"
        >
          {[
            { name: 'Java App', proto: 'SDK Pool', color: 'border-[#F59E0B]/40 text-[#FBBF24]' },
            { name: 'Node.js API', proto: 'TCP 7379', color: 'border-[#22C55E]/40 text-[#4ADE80]' },
            { name: 'Python App', proto: 'TCP 7379', color: 'border-[#3B82F6]/40 text-[#60A5FA]' }
          ].map((app) => (
            <div key={app.name} className={`rounded-xl border bg-[#111827] p-3 text-center transition-transform hover:-translate-y-0.5 ${app.color}`}>
              <div className="text-xs font-semibold text-[#F8FAFC]">{app.name}</div>
              <div className="text-[10px] font-mono opacity-80">{app.proto}</div>
            </div>
          ))}
        </div>

        {/* Animated Packet Stream */}
        <div className="h-10 relative flex items-center justify-center overflow-hidden">
          <div className="w-px h-full bg-gradient-to-b from-[#3B82F6]/50 via-[#6366F1] to-[#22D3EE]/50" />
          <AnimatePresence mode="wait">
            {packets.length > 0 && (() => {
              const pkt = packets[packets.length - 1];
              return (
                <motion.div
                  key={pkt.id}
                  initial={{ opacity: 0, y: pkt.kind === 'SET' ? -14 : 14, scale: 0.94 }}
                  animate={{ opacity: 1, y: 0, scale: 1 }}
                  exit={{ opacity: 0, y: pkt.kind === 'SET' ? 14 : -14, scale: 0.94 }}
                  transition={{ duration: 0.28 }}
                  className={`absolute z-10 whitespace-nowrap px-3.5 py-1 rounded-full text-[11px] font-mono border shadow-lg ${
                    pkt.kind === 'SET'
                      ? 'pkt-set bg-[#191D3A] border-[#6366F1]/80 text-[#E0E7FF]'
                      : 'pkt-get bg-[#0C2530] border-[#22D3EE]/80 text-[#ECFEFF]'
                  }`}
                >
                  {pkt.label}
                </motion.div>
              );
            })()}
          </AnimatePresence>
        </div>

        {/* Engine Layer */}
        <motion.div
          onMouseEnter={() => setHovered('engine')}
          onMouseLeave={() => setHovered(null)}
          whileHover={{ scale: 1.01 }}
          className="engine-layer rounded-xl border border-[#6366F1]/60 bg-gradient-to-r from-[#6366F1]/15 via-[#151D2A] to-[#3B82F6]/15 p-4 cursor-pointer"
        >
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2.5">
              <Cpu className="w-5 h-5 text-[#6366F1]" />
              <div>
                <div className="text-sm font-semibold">JCacheDB Core Engine</div>
                <div className="text-[11px] text-[#94A3B8]">Java 21 • Virtual Threads • RESP2 • TTL • LRU/LFU</div>
              </div>
            </div>
            <span className="text-[10px] font-mono px-2 py-0.5 rounded bg-[#22C55E]/15 text-[#22C55E] border border-[#22C55E]/30">
              localhost:7379
            </span>
          </div>
        </motion.div>

        {/* RAM Layer */}
        <motion.div
          onMouseEnter={() => setHovered('ram')}
          onMouseLeave={() => setHovered(null)}
          whileHover={{ scale: 1.01 }}
          className="rounded-xl border border-[#22D3EE]/40 bg-[#111827] p-3.5 cursor-pointer"
        >
          <div className="flex items-center justify-between mb-2">
            <div className="flex items-center gap-2 text-xs font-semibold text-[#22D3EE]">
              <Layers className="w-4 h-4" /> RAM Storage Layer (Fast Access)
            </div>
            <span className="text-[10px] font-mono text-[#94A3B8]">O(1) avg lookup</span>
          </div>
          <div className="grid grid-cols-3 gap-2 font-mono text-[10px]">
            {['user:101 → Alex', 'otp:9876 → 458921', `counter → ${counter}`].map((slot) => (
              <div key={slot} className="rounded bg-[#070A0F] border border-[#243041] px-2 py-1.5 text-[#E2E8F0] truncate">
                {slot}
              </div>
            ))}
          </div>
        </motion.div>

        {/* SSD Layer */}
        <motion.div
          onMouseEnter={() => setHovered('ssd')}
          onMouseLeave={() => setHovered(null)}
          whileHover={{ scale: 1.01 }}
          className="rounded-xl border border-[#243041] bg-[#0B101A] p-3.5 cursor-pointer flex items-center justify-between"
        >
          <div className="flex items-center gap-2 text-xs font-semibold text-[#F8FAFC]">
            <HardDrive className="w-4 h-4 text-[#F59E0B]" /> Local SSD Persistence Layer
          </div>
          <span className="text-[10px] font-mono text-[#94A3B8]">snapshot.jdb • appendonly.aof • CRC32</span>
        </motion.div>
      </div>

      {/* Hover Tooltip Bar */}
      <div className="mt-4 min-h-[40px] rounded-lg border border-[#243041] bg-[#070A0F] px-3 py-2 flex items-center text-xs">
        {hovered ? (
          <span>
            <strong className="text-[#22D3EE]">{TOOLTIPS[hovered].title}:</strong>{' '}
            <span className="text-[#94A3B8]">{TOOLTIPS[hovered].body}</span>
          </span>
        ) : (
          <span className="text-[#64748B]">Hover over Apps, Engine, RAM, or SSD layers to inspect what each component does.</span>
        )}
      </div>
    </div>
  );
}
