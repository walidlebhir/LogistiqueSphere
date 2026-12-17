import { LandingHeader } from './LandingHeader'
import { Hero } from './Hero'
import { ProSection } from './ProSection'
import { AppsSection, CtaBanner, HowItWorks, LandingFooter, PricingSection, StatsBand, TmsSection } from './Sections'

/** Site vitrine du SaaS LogiSphere (maquette extension/design/01_accueil). */
export default function LandingPage() {
  return (
    <div className="bg-white">
      <LandingHeader />
      <main>
        <Hero />
        <AppsSection />
        <StatsBand />
        <HowItWorks />
        <TmsSection />
        <ProSection />
        <PricingSection />
        <CtaBanner />
      </main>
      <LandingFooter />
    </div>
  )
}
