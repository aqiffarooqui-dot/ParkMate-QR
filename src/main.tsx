import React from 'react'
import ReactDOM from 'react-dom/client'
import App from './App'
import PublicVehicle from './PublicVehicle'
import './styles.css'

class AppErrorBoundary extends React.Component<React.PropsWithChildren, { failed: boolean }> {
  state = { failed: false }

  static getDerivedStateFromError() {
    return { failed: true }
  }

  componentDidCatch(error: Error) {
    console.error('ParkMate page render failed:', error)
  }

  render() {
    if (this.state.failed) {
      return <main className="public-shell">
        <section className="visitor-state-card">
          <div className="visitor-state-icon">!</div>
          <p className="visitor-kicker">PARKMATE QR</p>
          <h1>Page could not be opened</h1>
          <p>Something went wrong while loading this page. Please refresh and try again.</p>
          <button type="button" onClick={() => window.location.reload()}>Refresh page</button>
        </section>
      </main>
    }
    return this.props.children
  }
}

const routeMatch = window.location.pathname.match(new RegExp('^/v/([^/]+)/?$', 'i'))
let token = ''
if (routeMatch) {
  try {
    token = decodeURIComponent(routeMatch[1])
  } catch {
    token = ''
  }
}
const validToken = /^[a-f0-9]{32}$/i.test(token)
const page = routeMatch
  ? validToken
    ? <PublicVehicle token={token} />
    : <main className="public-shell"><section className="visitor-state-card"><p className="visitor-kicker">PARKMATE QR</p><h1>Invalid QR link</h1><p>This QR link is incomplete or damaged. Please scan the vehicle sticker again.</p></section></main>
  : <App />

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode><AppErrorBoundary>{page}</AppErrorBoundary></React.StrictMode>,
)
