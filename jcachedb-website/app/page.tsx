import Navbar from '@/components/Navbar';
import Hero from '@/components/Hero';
import DashboardPreview from '@/components/DashboardPreview';
import CacheSimulator from '@/components/CacheSimulator';
import DatabasePlayground from '@/components/DatabasePlayground';
import InteractiveFeatures from '@/components/InteractiveFeatures';
import ExecutionModes from '@/components/ExecutionModes';
import CodePlayground from '@/components/CodePlayground';
import UseCasesAndFaq from '@/components/UseCasesAndFaq';
import Footer from '@/components/Footer';

export default function HomePage() {
  return (
    <main className="min-h-screen bg-[#070A0F] text-[#F8FAFC]">
      <Navbar />
      <Hero />
      <DashboardPreview />
      <CacheSimulator />
      <DatabasePlayground />
      <InteractiveFeatures />
      <ExecutionModes />
      <CodePlayground />
      <UseCasesAndFaq />
      <Footer />
    </main>
  );
}
