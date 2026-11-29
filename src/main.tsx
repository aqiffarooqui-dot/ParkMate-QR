import React from 'react'
import ReactDOM from 'react-dom/client'
import App from './App'
import PublicVehicle from './PublicVehicle'
import './styles.css'

const match = window.location.pathname.match(/^\/v\/([a-f0-9]{32})$/i)
const page = match ? <PublicVehicle token={match[1]} /> : <App />

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode>{page}</React.StrictMode>,
)
