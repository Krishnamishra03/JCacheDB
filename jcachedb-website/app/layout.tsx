import type { Metadata } from 'next';
import './globals.css';

export const metadata: Metadata = {
  title: 'JCacheDB | Offline-First Java In-Memory Database',
  description:
    'Explore JCacheDB, a Java-powered local key-value database with embedded storage, caching, automatic expiration, persistence and interactive database management.',
  openGraph: {
    title: 'JCacheDB | Your Database. Your Machine. Your Control.',
    description:
      'Store, retrieve and manage data locally with a lightweight Java-powered in-memory key-value database engine.',
    type: 'website'
  }
};

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="en" className="dark">
      <body className="font-sans antialiased bg-[#070A0F] text-[#F8FAFC]">{children}</body>
    </html>
  );
}
