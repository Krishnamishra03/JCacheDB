'use client';

import { useState } from 'react';
import { Check, Copy, Play } from 'lucide-react';

const SNIPPETS = {
  Embedded: {
    status: 'Available (jcachedb-embedded)',
    output: 'Alex',
    code: `try (JCacheDB db = JCacheDB.open("./myapp")) {
    db.set("name", "Alex");
    String name = db.get("name");
    db.setEx("otp", 60, "458921");
    db.delete("city");
    System.out.println(name);
}`
  },
  Java: {
    status: 'Available (jcachedb-client)',
    output: 'Alex\n1',
    code: `try (JCacheClient client = new JCacheClient("127.0.0.1", 7379)) {
    client.set("username", "Alex");
    String name = client.get("username");
    client.setEx("session", 60, "active");
    long count = client.increment("visitors");
    System.out.println(name);
    System.out.println(count);
}`
  },
  Python: {
    status: 'Available & live-tested (clients/python/jcachedb.py)',
    output: 'Alex',
    code: `from jcachedb import JCacheClient

with JCacheClient(host="127.0.0.1", port=7379) as db:
    db.set("name", "Alex")
    db.set_ex("otp", 60, "458921")
    print(db.get("name"))`
  },
  'Node.js': {
    status: 'Available & live-tested (clients/nodejs/jcachedb.js)',
    output: 'Alex',
    code: `import { JCacheClient } from './jcachedb.js';

const db = new JCacheClient({ host: '127.0.0.1', port: 7379 });
await db.connect();
await db.set('name', 'Alex');
console.log(await db.get('name'));
db.close();`
  }
} as const;

type Lang = keyof typeof SNIPPETS;

export default function CodePlayground() {
  const [lang, setLang] = useState<Lang>('Embedded');
  const [copied, setCopied] = useState(false);
  const [simLine, setSimLine] = useState<number | null>(null);
  const [ran, setRan] = useState(false);

  const snippet = SNIPPETS[lang];
  const lines = snippet.code.split('\n');

  const handleCopy = () => {
    navigator.clipboard?.writeText(snippet.code);
    setCopied(true);
    setTimeout(() => setCopied(false), 1500);
  };

  const simulate = () => {
    setRan(false);
    setSimLine(0);
    let idx = 0;
    const id = setInterval(() => {
      idx++;
      if (idx >= lines.length) {
        clearInterval(id);
        setSimLine(null);
        setRan(true);
      } else {
        setSimLine(idx);
      }
    }, 260);
  };

  return (
    <section id="developers" className="max-w-7xl mx-auto px-4 sm:px-6 py-20">
      <div className="text-center max-w-2xl mx-auto mb-10">
        <span className="text-xs font-mono uppercase tracking-wider text-[#6366F1]">Developer Integration</span>
        <h2 className="text-3xl sm:text-4xl font-bold mt-2">Connect with the tools you already use.</h2>
        <p className="text-xs text-[#94A3B8] mt-2">Built locally in this repository (not published to Maven Central / npm / PyPI yet).</p>
      </div>

      <div className="rounded-2xl border border-[#243041] bg-[#0C111B] overflow-hidden max-w-4xl mx-auto">
        <div className="flex flex-wrap items-center justify-between gap-2 px-4 py-2.5 border-b border-[#243041] bg-[#090D14]">
          <div className="flex gap-1.5">
            {(Object.keys(SNIPPETS) as Lang[]).map((l) => (
              <button
                key={l}
                type="button"
                onClick={() => { setLang(l); setRan(false); setSimLine(null); }}
                className={`px-3 py-1 rounded-md text-xs font-mono ${lang === l ? 'bg-[#6366F1]/25 text-[#A5B4FC] border border-[#6366F1]/40' : 'text-[#94A3B8] hover:text-[#F8FAFC]'}`}
              >
                {l}
              </button>
            ))}
          </div>
          <div className="flex items-center gap-2">
            <button type="button" onClick={simulate} className="px-3 py-1 rounded-md bg-[#22C55E]/15 border border-[#22C55E]/40 text-[#4ADE80] text-xs inline-flex items-center gap-1">
              <Play className="w-3 h-3" /> Simulate
            </button>
            <button type="button" onClick={handleCopy} className="px-2.5 py-1 rounded-md border border-[#243041] text-xs text-[#94A3B8] hover:text-[#F8FAFC] inline-flex items-center gap-1">
              {copied ? <Check className="w-3 h-3 text-[#22C55E]" /> : <Copy className="w-3 h-3" />}
              {copied ? 'Copied' : 'Copy'}
            </button>
          </div>
        </div>

        <div className="px-4 py-1.5 text-[11px] font-mono text-[#22D3EE] border-b border-[#243041]/60 bg-[#0C111B]">
          Status: {snippet.status}
        </div>

        <pre className="p-4 text-xs sm:text-sm font-mono overflow-x-auto leading-relaxed">
          {lines.map((line, i) => (
            <div key={i} className={`flex gap-4 px-2 rounded ${simLine === i ? 'bg-[#6366F1]/25' : ''}`}>
              <span className="text-[#475569] select-none w-5 text-right">{i + 1}</span>
              <code className="text-[#E2E8F0]">{line || ' '}</code>
            </div>
          ))}
        </pre>

        {ran && (
          <div className="border-t border-[#243041] bg-[#070A0F] px-4 py-3 font-mono text-xs">
            <div className="text-[#64748B] mb-1">Simulated Output:</div>
            <pre className="text-[#22C55E]">{snippet.output}</pre>
          </div>
        )}
      </div>
    </section>
  );
}
