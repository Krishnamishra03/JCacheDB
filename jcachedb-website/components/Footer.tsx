import { Database } from 'lucide-react';

export default function Footer() {
  return (
    <footer className="border-t border-[#243041] bg-[#070A0F] py-12">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 flex flex-col sm:flex-row items-center justify-between gap-4 text-xs text-[#94A3B8]">
        <div className="flex items-center gap-2">
          <Database className="w-4 h-4 text-[#6366F1]" />
          <span className="font-semibold text-[#F8FAFC]">JCacheDB</span>
          <span>— Offline-First Java In-Memory Database</span>
        </div>
        <div>Built with Java 21 • <span className="text-[#F8FAFC] font-medium">JCacheDB Community</span></div>
      </div>
    </footer>
  );
}
