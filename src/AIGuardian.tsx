import type { Vehicle } from './types'

type Props = {
  vehicle: Vehicle | null
}

const modules = [
  { icon: '✦', title: 'AI Copilot', detail: 'Ask questions about your vehicle records.', status: 'Phase 1' },
  { icon: '⌁', title: 'Predictive Maintenance', detail: 'Estimate upcoming care from service history.', status: 'Planned' },
  { icon: '◈', title: 'AI Damage Inspector', detail: 'Review photos for visible damage indicators.', status: 'Planned' },
  { icon: '🎙', title: 'Voice Assistant', detail: 'Use Hindi or English voice commands.', status: 'Planned' },
  { icon: '▤', title: 'Vehicle Life Timeline', detail: 'Keep ownership, service and repair events together.', status: 'Planned' },
  { icon: '⌖', title: 'Community Road Hazards', detail: 'View and report potholes and road hazards.', status: 'Planned' },
]

export default function AIGuardian({ vehicle }: Props) {
  return <section className="ai-guardian" aria-labelledby="ai-guardian-title">
    <div className="ai-guardian-hero">
      <div>
        <p className="eyebrow">PARKMATE INTELLIGENCE</p>
        <h2 id="ai-guardian-title">AI Vehicle Guardian</h2>
        <p>Your vehicle assistant, bringing care, safety and useful insights into one private space.</p>
      </div>
      <span className="ai-guardian-mark" aria-hidden="true">✦</span>
    </div>
    <div className="ai-guardian-context">
      <span>ACTIVE VEHICLE</span>
      <strong>{vehicle ? vehicle.makeModel : 'No vehicle selected'}</strong>
      <small>{vehicle ? vehicle.registration : 'Add a vehicle to unlock vehicle-specific insights.'}</small>
    </div>
    <div className="ai-guardian-grid">
      {modules.map((item, index) => <article className="ai-guardian-module" key={item.title}>
        <span className="ai-guardian-module-icon">{item.icon}</span>
        <div><small>0{index + 1} · {item.status.toUpperCase()}</small><h3>{item.title}</h3><p>{item.detail}</p></div>
      </article>)}
    </div>
    <p className="ai-guardian-privacy">🔒 AI features will use only the data and permissions needed for each task. Private vehicle records will never be exposed on the public QR page.</p>
  </section>
}
