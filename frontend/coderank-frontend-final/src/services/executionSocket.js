/**
 * executionSocket.js - WebSocket client for the interactive console.
 *
 * One socket per run:  open -> send "start" -> receive stdout/stderr chunks
 *                      -> send "stdin" lines while it runs -> receive "exit".
 *
 * Messages (JSON):
 *   to server:   { type: 'start', language, code } | { type: 'stdin', data } | { type: 'stop' }
 *   from server: { type: 'started' | 'stdout' | 'stderr' | 'exit' | 'error', ... }
 *
 * The same JWT that Axios uses is sent as ?token= (browsers cannot set
 * headers on a WebSocket).
 */
export function openExecutionSocket({ language, code, onMessage, onClose }) {
  const proto = window.location.protocol === 'https:' ? 'wss' : 'ws'
  const token = encodeURIComponent(localStorage.getItem('coderank_token') || '')
  const ws = new WebSocket(`${proto}://${window.location.host}/ws/execute?token=${token}`)

  let finished = false   // true once the server told us the run is over

  ws.onopen = () => ws.send(JSON.stringify({ type: 'start', language, code }))

  ws.onmessage = (event) => {
    let msg
    try { msg = JSON.parse(event.data) } catch { return }
    if (msg.type === 'exit' || msg.type === 'error') finished = true
    onMessage(msg)
  }

  ws.onclose = () => onClose(finished)
  ws.onerror = () => { /* onclose follows and reports it */ }

  return {
    sendInput: (data) => ws.readyState === WebSocket.OPEN && ws.send(JSON.stringify({ type: 'stdin', data })),
    stop:      ()     => ws.readyState === WebSocket.OPEN && ws.send(JSON.stringify({ type: 'stop' })),
    close:     ()     => ws.close(),
  }
}
