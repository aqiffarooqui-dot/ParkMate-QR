import { useMemo, useState } from 'react'

type Tab = 'overview' | 'rules' | 'signs' | 'quiz' | 'checklist' | 'tools' | 'emergency'

const rules = [
  { title: 'Helmet & seat belt', body: 'Wear a properly fastened, certified helmet on two-wheelers. Driver and passengers should use seat belts wherever fitted.' },
  { title: 'Speed limits', body: 'Follow the speed limit displayed for the road and vehicle class. Limits vary by road, location and vehicle type; never rely on a generic number.' },
  { title: 'Signals & stop lines', body: 'Stop before the stop line on red. Do not block pedestrian crossings or junctions. Proceed only when the signal and road are clear.' },
  { title: 'Lane discipline', body: 'Keep to your lane, signal before changing lanes or turning, check mirrors and blind spots, and avoid weaving.' },
  { title: 'Overtaking', body: 'Overtake only where permitted and visibility is clear. Never overtake near bends, junctions, crossings or solid-line restrictions.' },
  { title: 'Mobile phones', body: 'Do not hold or operate a phone while driving. Set navigation and music before moving; pull over safely if you need to use the phone.' },
  { title: 'Drink / drug driving', body: 'Never drive after consuming alcohol or impairing substances. Arrange a sober driver or another safe way home.' },
  { title: 'Pedestrians & emergency vehicles', body: 'Slow down near schools and crossings. Give way safely to ambulances and other emergency vehicles; do not follow them to bypass traffic.' },
]

const signs = [
  ['🛑', 'STOP', 'Come to a complete stop, check all directions, then proceed when safe.'],
  ['⛔', 'NO ENTRY', 'Do not enter from this direction.'],
  ['🚫', 'NO PARKING', 'Parking is prohibited where this sign applies.'],
  ['↪️', 'NO U-TURN', 'U-turns are not permitted at this location.'],
  ['⚠️', 'CAUTION', 'Slow down and watch for the specific hazard shown or described.'],
  ['🚸', 'SCHOOL / CHILDREN', 'Reduce speed and be prepared to stop for children crossing.'],
  ['🚶', 'PEDESTRIAN CROSSING', 'Slow down and give pedestrians the right of way.'],
  ['🏥', 'HOSPITAL', 'Hospital nearby; avoid unnecessary horn use and drive carefully.'],
]

const questions = [
  { q: 'What should you do when the traffic signal is red?', options: ['Speed up to cross', 'Stop before the stop line', 'Stop on the pedestrian crossing'], answer: 1, why: 'Stop before the stop line and wait for a permitted signal.' },
  { q: 'When should you use a mobile phone while driving?', options: ['Only at low speed', 'When traffic is slow', 'After safely parking'], answer: 2, why: 'Park safely before using a handheld phone.' },
  { q: 'What is the safest action when an ambulance approaches with its siren on?', options: ['Race ahead', 'Give way safely', 'Follow closely'], answer: 1, why: 'Make room safely without creating another hazard.' },
  { q: 'Before changing lanes, you should:', options: ['Signal and check mirrors/blind spot', 'Only sound the horn', 'Move immediately'], answer: 0, why: 'Signal, check mirrors and blind spots, then move only when safe.' },
  { q: 'What should you do after drinking alcohol?', options: ['Drive slowly', 'Wait 15 minutes', 'Do not drive; arrange a sober ride'], answer: 2, why: 'There is no safe shortcut: do not drive while impaired.' },
]

const checklistItems = [
  'Tyres look properly inflated and have no visible damage',
  'Brakes, indicators, headlamps and tail lamps work',
  'Mirrors, windscreen and number plate are clear',
  'Helmet / seat belt is ready for every occupant',
  'Fuel or battery range is sufficient for the trip',
  'Driving licence, RC, insurance and PUC are valid and accessible',
  'Phone is mounted / navigation is set before moving',
]

export default function RoadSafetyHub() {
  const [tab, setTab] = useState<Tab>('overview')
  const [checked, setChecked] = useState<string[]>([])
  const [questionIndex, setQuestionIndex] = useState(0)
  const [answers, setAnswers] = useState<number[]>([])
  const [quizComplete, setQuizComplete] = useState(false)
  const [distance, setDistance] = useState('100')
  const [fuel, setFuel] = useState('8')
  const [price, setPrice] = useState('100')
  const [expandedRule, setExpandedRule] = useState<number | null>(0)

  const score = useMemo(() => answers.reduce((sum, answer, index) => sum + (answer === questions[index]?.answer ? 1 : 0), 0), [answers])
  const mileage = Number(distance) > 0 && Number(fuel) > 0 ? Number(distance) / Number(fuel) : 0
  const tripCost = Number(fuel) >= 0 && Number(price) >= 0 ? Number(fuel) * Number(price) : 0

  function answerQuestion(option: number) {
    if (answers[questionIndex] !== undefined) return
    setAnswers(old => [...old, option])
  }

  function nextQuestion() {
    if (questionIndex < questions.length - 1) setQuestionIndex(index => index + 1)
    else setQuizComplete(true)
  }

  function restartQuiz() {
    setQuestionIndex(0)
    setAnswers([])
    setQuizComplete(false)
  }

  const tabs: [Tab, string, string][] = [
    ['overview', '⌂', 'Overview'], ['rules', '⚖', 'Rules'], ['signs', '🚦', 'Signs'],
    ['quiz', '✦', 'Quiz'], ['checklist', '✓', 'Checklist'], ['tools', '⌗', 'Tools'], ['emergency', '✚', 'Emergency'],
  ]

  return <section className="road-safety-hub">
    <div className="road-hub-hero">
      <div><p className="eyebrow">PARKMATE · SMART MOBILITY</p><h2>Road Safety <span>&amp; Driving Hub</span></h2><p>Practical driving guidance, traffic learning and trip tools — available without a paid AI service.</p></div>
      <div className="road-hub-mark" aria-hidden="true">🛣️</div>
    </div>
    <div className="road-hub-tabs" role="tablist" aria-label="Road safety sections">
      {tabs.map(([id, icon, label]) => <button key={id} role="tab" aria-selected={tab === id} className={tab === id ? 'active' : ''} onClick={() => setTab(id)}><span>{icon}</span>{label}</button>)}
    </div>

    {tab === 'overview' && <div className="road-hub-grid">
      <article className="road-hub-card road-hub-feature"><span className="road-hub-icon">🛡️</span><p className="eyebrow">DRIVE SMART</p><h3>Every trip starts with safety.</h3><p>Review the checklist, know the signs and stay alert. ParkMate's guidance is educational — always follow posted signs and instructions from authorities.</p><button onClick={() => setTab('checklist')}>Start pre-drive check ↗</button></article>
      <article className="road-hub-card"><span className="road-hub-icon">🚦</span><h3>Traffic rules</h3><p>Simple explanations of common road-safety practices.</p><button className="road-hub-link" onClick={() => setTab('rules')}>Explore rules →</button></article>
      <article className="road-hub-card"><span className="road-hub-icon">🪧</span><h3>Road signs</h3><p>Learn common signs and what action they require.</p><button className="road-hub-link" onClick={() => setTab('signs')}>Learn signs →</button></article>
      <article className="road-hub-card"><span className="road-hub-icon">🎯</span><h3>Daily road quiz</h3><p>Test your knowledge with a short practice quiz.</p><button className="road-hub-link" onClick={() => setTab('quiz')}>Take the quiz →</button></article>
      <article className="road-hub-card"><span className="road-hub-icon">⛽</span><h3>Trip cost calculator</h3><p>Estimate fuel use and trip fuel cost.</p><button className="road-hub-link" onClick={() => setTab('tools')}>Open tools →</button></article>
      <article className="road-hub-card"><span className="road-hub-icon">🆘</span><h3>Emergency guide</h3><p>Know the immediate safe steps after a road incident.</p><button className="road-hub-link" onClick={() => setTab('emergency')}>View guide →</button></article>
      <p className="road-hub-disclaimer">Learning content is general information, not legal advice. Traffic rules, fines and speed limits can change and may vary by state, road and vehicle class. Follow current official instructions and road signs.</p>
    </div>}

    {tab === 'rules' && <div className="road-hub-card"><div className="road-hub-section-heading"><div><p className="eyebrow">INDIA · ROAD-SAFETY BASICS</p><h3>Know the rules. Reach safely.</h3></div><span>08 TOPICS</span></div>{rules.map((rule, index) => <div className="road-hub-accordion" key={rule.title}><button onClick={() => setExpandedRule(expandedRule === index ? null : index)} aria-expanded={expandedRule === index}><b>{String(index + 1).padStart(2, '0')} · {rule.title}</b><span>{expandedRule === index ? '−' : '+'}</span></button>{expandedRule === index && <p>{rule.body}</p>}</div>)}</div>}

    {tab === 'signs' && <div className="road-hub-card"><div className="road-hub-section-heading"><div><p className="eyebrow">QUICK REFERENCE</p><h3>Common road signs</h3></div><span>LEARN &amp; REVISE</span></div><div className="road-hub-sign-grid">{signs.map(([icon, title, body]) => <article className="road-hub-sign" key={title}><span>{icon}</span><b>{title}</b><p>{body}</p></article>)}</div><p className="road-hub-disclaimer">Illustrative symbols are learning aids, not exact reproductions of official Indian road-sign artwork.</p></div>}

    {tab === 'quiz' && <div className="road-hub-card road-hub-quiz">{quizComplete ? <><p className="eyebrow">QUIZ COMPLETE</p><h3>Your score: {score} / {questions.length}</h3><p>{score === questions.length ? 'Excellent work. Keep following safe driving practices.' : 'Review the rules and signs, then try again.'}</p><button onClick={restartQuiz}>Restart quiz</button></> : <><p className="eyebrow">KNOWLEDGE CHECK · {questionIndex + 1} / {questions.length}</p><div className="road-hub-progress"><span style={{ width: ((questionIndex + 1) / questions.length * 100) + '%' }} /></div><h3>{questions[questionIndex].q}</h3><div className="road-hub-options">{questions[questionIndex].options.map((option, index) => <button key={option} disabled={answers[questionIndex] !== undefined} className={answers[questionIndex] !== undefined && index === questions[questionIndex].answer ? 'correct' : answers[questionIndex] === index ? 'incorrect' : ''} onClick={() => answerQuestion(index)}>{option}</button>)}</div>{answers[questionIndex] !== undefined && <div className="road-hub-feedback"><b>{answers[questionIndex] === questions[questionIndex].answer ? 'Correct — well done!' : 'Not quite. Learn the safe action:'}</b><p>{questions[questionIndex].why}</p><button onClick={nextQuestion}>{questionIndex === questions.length - 1 ? 'View final score' : 'Next question'}</button></div>}<p className="road-hub-score">Current score: {score} / {answers.length}</p></>}</div>}

    {tab === 'checklist' && <div className="road-hub-card"><div className="road-hub-section-heading"><div><p className="eyebrow">BEFORE YOU MOVE</p><h3>Pre-drive safety check</h3></div><span>{checked.length}/{checklistItems.length} DONE</span></div><div className="road-hub-checklist">{checklistItems.map(item => <label key={item}><input type="checkbox" checked={checked.includes(item)} onChange={event => setChecked(old => event.target.checked ? [...old, item] : old.filter(value => value !== item))}/><span>{item}</span></label>)}</div><div className="road-hub-check-footer"><span>{checked.length === checklistItems.length ? 'Ready — drive safely.' : 'Complete the checks relevant to your vehicle.'}</span><button className="road-hub-link" onClick={() => setChecked([])}>Reset checklist</button></div></div>}

    {tab === 'tools' && <div className="road-hub-card"><div className="road-hub-section-heading"><div><p className="eyebrow">NO API · LOCAL CALCULATORS</p><h3>Trip &amp; mileage tools</h3></div><span>ON DEVICE</span></div><div className="road-hub-tools"><label>Distance (km)<input type="number" min="0" value={distance} onChange={event => setDistance(event.target.value)} /></label><label>Fuel used (litres)<input type="number" min="0" value={fuel} onChange={event => setFuel(event.target.value)} /></label><div className="road-hub-result"><small>Estimated mileage</small><strong>{mileage ? mileage.toFixed(1) + ' km/L' : '—'}</strong></div><label>Fuel price (₹ / litre)<input type="number" min="0" value={price} onChange={event => setPrice(event.target.value)} /></label><div className="road-hub-result"><small>Estimated fuel cost for entered fuel</small><strong>₹{tripCost.toFixed(2)}</strong></div></div><p className="road-hub-disclaimer">Estimates only. Actual mileage and cost depend on driving conditions, vehicle condition and current fuel prices.</p></div>}

    {tab === 'emergency' && <div className="road-hub-card road-hub-emergency"><p className="eyebrow">KEEP CALM · PROTECT LIFE FIRST</p><h3>Road incident: immediate safe steps</h3><ol><li>Stop in a safe place if possible. Switch on hazard lights and move away from moving traffic only if it is safe.</li><li>Call <b>112</b> in India for emergency assistance when anyone is injured or in immediate danger.</li><li>Do not move a seriously injured person unless there is immediate danger. Avoid giving food, drink or medication.</li><li>Share the exact location, number of people affected and visible hazards with emergency responders.</li><li>Do not stand in the roadway to take photos. Exchange details and document the scene only when safe and lawful.</li><li>Follow instructions from emergency responders and local authorities.</li></ol><a className="road-hub-call" href="tel:112">Call 112 · India emergency</a><p className="road-hub-disclaimer">For a medical emergency, contact emergency services immediately. This checklist does not replace professional medical or police assistance.</p></div>}
  </section>
}
