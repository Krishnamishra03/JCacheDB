import { FormEvent, useEffect, useState } from 'react';
import { Activity, Database, Terminal, AlertTriangle, Server } from 'lucide-react';

interface StatsResponse {
  status: string;
  totalKeys: number;
  jvmHeapUsedBytes: number;
  jvmHeapMaxBytes: number;
  info: string;
}

interface CommandHistoryItem {
  command: string;
  response: string;
  elapsedMs: number;
}

const API_BASE = 'http://127.0.0.1:8080/api/v1';

export default function App() {
  const [stats, setStats] = useState<StatsResponse | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [command, setCommand] = useState('');
  const [history, setHistory] = useState<CommandHistoryItem[]>([]);

  const fetchStats = async () => {
    try {
      const res = await fetch(`${API_BASE}/stats`);
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const data: StatsResponse = await res.json();
      setStats(data);
      setError(null);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unable to reach Admin API');
      setStats(null);
    }
  };

  useEffect(() => {
    fetchStats();
    const id = setInterval(fetchStats, 2000);
    return () => clearInterval(id);
  }, []);

  const handleRun = async (e: FormEvent) => {
    e.preventDefault();
    const trimmed = command.trim();
    if (!trimmed) return;

    const upper = trimmed.toUpperCase();
    if (upper === 'FLUSHDB' || upper === 'FLUSHALL') {
      const confirmed = window.confirm(`Are you sure you want to execute destructive command: ${upper}?`);
      if (!confirmed) return;
    }

    try {
      const res = await fetch(`${API_BASE}/commands/execute`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ command: trimmed })
      });
      const data = await res.json();
      setHistory((prev) => [{ command: trimmed, response: data.response ?? data.error, elapsedMs: data.elapsedMs ?? 0 }, ...prev.slice(0, 49)]);
      setCommand('');
      fetchStats();
    } catch (err) {
      setHistory((prev) => [{ command: trimmed, response: `ERROR: ${err instanceof Error ? err.message : 'Request failed'}`, elapsedMs: 0 }, ...prev]);
    }
  };

  return (
    <div className="min-h-screen bg-[#0B1120] text-[#F8FAFC] p-6">
      <header className="max-w-6xl mx-auto flex items-center justify-between border-b border-slate-800 pb-4 mb-6">
        <div className="flex items-center gap-3">
          <Database className="text-[#6366F1] w-7 h-7" />
          <div>
            <h1 className="text-xl font-semibold">JCacheDB Admin Dashboard</h1>
            <p className="text-xs text-slate-400">Live telemetry from Admin API ({API_BASE}) — zero mock data</p>
          </div>
        </div>
        <span className={`px-3 py-1 rounded-full text-xs font-medium ${stats?.status === 'UP' ? 'bg-[#10B981]/20 text-[#10B981]' : 'bg-[#EF4444]/20 text-[#EF4444]'}`}>
          {stats?.status === 'UP' ? 'CONNECTED' : 'DISCONNECTED'}
        </span>
      </header>

      <main className="max-w-6xl mx-auto space-y-6">
        {error && (
          <div className="bg-[#EF4444]/10 border border-[#EF4444]/40 text-[#EF4444] rounded-lg p-4 flex items-center gap-3 text-sm">
            <AlertTriangle className="w-5 h-5 shrink-0" />
            <span>Admin API unreachable ({error}). Start JCacheDB server and AdminApiServer on port 8080.</span>
          </div>
        )}

        <section className="grid grid-cols-1 md:grid-cols-3 gap-4">
          <div className="bg-[#111827] border border-slate-800 rounded-xl p-5">
            <div className="flex items-center justify-between text-slate-400 text-xs mb-2">
              <span>TOTAL KEYS</span>
              <Server className="w-4 h-4 text-[#6366F1]" />
            </div>
            <div className="text-3xl font-bold">{stats ? stats.totalKeys.toLocaleString() : '—'}</div>
          </div>

          <div className="bg-[#111827] border border-slate-800 rounded-xl p-5">
            <div className="flex items-center justify-between text-slate-400 text-xs mb-2">
              <span>JVM HEAP USED</span>
              <Activity className="w-4 h-4 text-[#10B981]" />
            </div>
            <div className="text-3xl font-bold">
              {stats ? `${(stats.jvmHeapUsedBytes / 1048576).toFixed(1)} MB` : '—'}
            </div>
          </div>

          <div className="bg-[#111827] border border-slate-800 rounded-xl p-5">
            <div className="text-slate-400 text-xs mb-2">SERVER INFO</div>
            <div className="text-xs font-mono text-slate-300 break-words">{stats?.info ?? 'Waiting for server…'}</div>
          </div>
        </section>

        <section className="bg-[#111827] border border-slate-800 rounded-xl p-5">
          <div className="flex items-center gap-2 mb-4">
            <Terminal className="w-5 h-5 text-[#6366F1]" />
            <h2 className="font-semibold">Interactive Command Terminal</h2>
          </div>

          <form onSubmit={handleRun} className="flex gap-2 mb-4">
            <input
              type="text"
              value={command}
              onChange={(e) => setCommand(e.target.value)}
              placeholder="e.g. SET name Krishna | GET name | INCR counter | DBSIZE"
              className="flex-1 bg-[#0B1120] border border-slate-700 rounded-lg px-4 py-2 text-sm font-mono focus:outline-none focus:border-[#6366F1]"
            />
            <button
              type="submit"
              className="bg-[#6366F1] hover:bg-[#4F46E5] px-5 py-2 rounded-lg text-sm font-medium transition-colors"
            >
              Execute
            </button>
          </form>

          <div className="space-y-2 max-h-80 overflow-y-auto font-mono text-xs">
            {history.length === 0 ? (
              <p className="text-slate-500">No commands executed yet.</p>
            ) : (
              history.map((item, idx) => (
                <div key={idx} className="bg-[#0B1120] border border-slate-800 rounded-lg p-3">
                  <div className="flex justify-between text-slate-400 mb-1">
                    <span className="text-[#6366F1]">&gt; {item.command}</span>
                    <span>{item.elapsedMs.toFixed(2)} ms</span>
                  </div>
                  <div className="text-[#F8FAFC] whitespace-pre-wrap">{item.response}</div>
                </div>
              ))
            )}
          </div>
        </section>
      </main>
    </div>
  );
}
