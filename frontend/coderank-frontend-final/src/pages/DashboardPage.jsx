import { useState, useCallback, useRef, useEffect } from 'react'
import { toast } from 'react-hot-toast'
import { Play, Square, Loader, Code2, History } from 'lucide-react'
import Navbar from '../components/common/Navbar'
import LanguageSelector, { LANGUAGES } from '../components/editor/LanguageSelector'
import CodeEditor from '../components/editor/CodeEditor'
import OutputConsole from '../components/output/OutputConsole'
import ExecutionHistory from '../components/history/ExecutionHistory'
import { openExecutionSocket } from '../services/executionSocket'

/**
 * DashboardPage - the main page of the application.
 *
 * Layout:
 *   ┌─────────────────────────────────────────────────────┐
 *   │  Navbar                                             │
 *   ├──────────┬──────────────────────────┬───────────────┤
 *   │  Tab bar │  Toolbar (lang + run)    │               │
 *   │  Editor  │  Monaco Code Editor      │  Output Panel │
 *   │  History │  [stdin input]           │               │
 *   └──────────┴──────────────────────────┴───────────────┘
 *
 * State:
 *   activeTab   - 'editor' or 'history' (sidebar tabs)
 *   language    - currently selected language object
 *   code        - current code in the editor
 *   result      - a finished result (e.g. loaded from history)
 *   terminal    - the live run shown in the console: { segments, running, status, executionTime }
 *                 (output streams in over a WebSocket; the user types into the console itself)
 */
export default function DashboardPage() {
  const [activeTab,  setActiveTab]  = useState('editor')
  const [language,   setLanguage]   = useState(LANGUAGES[0])      // Java by default
  const [code,       setCode]       = useState(LANGUAGES[0].template)
  const [result,     setResult]     = useState(null)
  const [terminal,   setTerminal]   = useState(null)
  const socketRef = useRef(null)

  const executing = !!terminal?.running

  // Never leave a program running when the page is closed
  useEffect(() => () => socketRef.current?.close(), [])

  // Append text to the console (merging with the previous chunk of the same kind)
  const appendSegment = (type, text, extra = {}) =>
    setTerminal((t) => {
      if (!t) return t
      const segs = t.segments.slice()
      const last = segs[segs.length - 1]
      if (last && last.type === type && type !== 'system') {
        segs[segs.length - 1] = { ...last, text: last.text + text }
      } else {
        segs.push({ type, text, ...extra })
      }
      return { ...t, segments: segs }
    })

  // Final line: "Execution completed successfully." after one blank line
  const appendSystemLine = (text, status) =>
    setTerminal((t) => {
      if (!t) return t
      const all = t.segments.map(seg => seg.text).join('')
      const gap = all.length === 0 ? '' : all.endsWith('\n') ? '\n' : '\n\n'
      return { ...t, segments: [...t.segments, { type: 'system', text: gap + text + '\n', status }] }
    })

  const stopSocket = () => {
    socketRef.current?.close()
    socketRef.current = null
  }

  // ── Switch language ─────────────────────────────────────────
  const handleLanguageChange = (lang) => {
    stopSocket()              // stops a running program (server kills its container)
    setLanguage(lang)
    setCode(lang.template)   // reset to starter code for that language
    setResult(null)           // clear previous output
    setTerminal(null)
  }

  // ── Run code ────────────────────────────────────────────────
  // Opens a WebSocket: the backend starts the Docker container and streams
  // stdout/stderr back while the program runs. Input typed in the console
  // is sent over the same socket.
  const handleRunCode = useCallback(() => {
    if (!code.trim()) {
      toast.error('Please write some code first')
      return
    }

    stopSocket()
    setResult(null)
    setTerminal({ segments: [], running: true, status: null, executionTime: null })

    socketRef.current = openExecutionSocket({
      language: language.value,
      code,
      onMessage: (msg) => {
        switch (msg.type) {
          case 'stdout':
          case 'stderr':
            appendSegment(msg.type, msg.data)
            break
          case 'exit':
            appendSystemLine(msg.message || 'Execution finished.', msg.status)
            setTerminal((t) => t && { ...t, running: false, status: msg.status, executionTime: msg.executionTime })
            if (msg.status === 'SUCCESS') toast.success(`Executed in ${msg.executionTime}`)
            else if (!msg.stopped)        toast.error(msg.status.replace(/_/g, ' '))
            stopSocket()
            break
          case 'error':
            appendSystemLine(msg.message, 'SYSTEM_ERROR')
            setTerminal((t) => t && { ...t, running: false, status: 'SYSTEM_ERROR' })
            toast.error(msg.message)
            stopSocket()
            break
          default:
            break
        }
      },
      onClose: (finished) => {
        // Socket dropped before the server said "exit" (backend down, network, 401 ...)
        if (!finished) {
          setTerminal((t) => {
            if (!t || !t.running) return t
            const text = 'Connection to the execution server was lost. Is the backend running?'
            return { ...t, running: false, status: 'SYSTEM_ERROR',
                     segments: [...t.segments, { type: 'system', text: '\n' + text + '\n', status: 'SYSTEM_ERROR' }] }
          })
        }
      },
    })
  }, [code, language])

  // ── Console typing: echo locally (like a terminal) and send to the program ──
  const handleConsoleInput = (line) => {
    appendSegment('stdin', line + '\n')
    socketRef.current?.sendInput(line + '\n')
  }

  // ── Stop button ─────────────────────────────────────────────
  const handleStop = () => socketRef.current?.stop()

  // ── Load code from history ──────────────────────────────────
  const handleLoadCode = (item) => {
    const lang = LANGUAGES.find(l => l.value === item.language) || LANGUAGES[0]
    stopSocket()
    setTerminal(null)
    setLanguage(lang)
    setCode(item.sourceCode)
    setResult({
      status:        item.status,
      output:        item.output,
      error:         item.error,
      executionTime: item.executionTime
    })
    setActiveTab('editor')
    toast.success('Code loaded from history')
  }

  return (
    <div className="flex flex-col h-screen bg-[#1e1e2e] overflow-hidden">

      {/* ── Top navbar ─────────────────────────────────────── */}
      <Navbar />

      {/* ── Main layout ────────────────────────────────────── */}
      <div className="flex flex-1 overflow-hidden">

        {/* ── Left sidebar tabs ─────────────────────────────── */}
        <div className="w-14 bg-[#181825] border-r border-[#313244] flex flex-col items-center pt-3 gap-1 shrink-0">
          <SidebarTab
            icon={<Code2 size={18} />}
            label="Editor"
            active={activeTab === 'editor'}
            onClick={() => setActiveTab('editor')}
          />
          <SidebarTab
            icon={<History size={18} />}
            label="History"
            active={activeTab === 'history'}
            onClick={() => setActiveTab('history')}
          />
        </div>

        {/* ── Main content area ─────────────────────────────── */}
        <div className="flex-1 overflow-hidden">

          {/* ── EDITOR TAB ──────────────────────────────────── */}
          {activeTab === 'editor' && (
            <div className="flex flex-col h-full">

              {/* Toolbar */}
              <div className="flex items-center justify-between px-4 py-2.5 bg-[#181825]
                              border-b border-[#313244] shrink-0 gap-3">
                {/* Language buttons */}
                <LanguageSelector selected={language} onChange={handleLanguageChange} />

                <div className="flex items-center gap-2">
                  {/* STOP button (only while a program is running) */}
                  {executing && (
                    <button
                      onClick={handleStop}
                      className="flex items-center gap-2 px-4 py-2 bg-red-600 hover:bg-red-500
                                 text-white font-semibold rounded-lg transition-colors duration-200 text-sm"
                    >
                      <Square size={14} fill="currentColor" />Stop
                    </button>
                  )}

                  {/* RUN button */}
                  <button
                    onClick={handleRunCode}
                    disabled={executing}
                    className="btn-primary"
                  >
                    {executing
                      ? <><Loader size={15} className="spin" />Running...</>
                      : <><Play size={15} fill="currentColor" />Run Code</>
                    }
                  </button>
                </div>
              </div>

              {/* Editor + Output split */}
              <div className="flex flex-1 overflow-hidden">

                {/* Code editor (takes remaining width) */}
                <div className="flex-1 flex flex-col p-3 overflow-hidden min-w-0">
                  <CodeEditor
                    language={language}
                    value={code}
                    onChange={setCode}
                  />
                </div>

                {/* Output panel (fixed 380px wide) */}
                <div className="w-96 flex flex-col border-l border-[#313244] overflow-hidden shrink-0">
                  <OutputConsole result={result} loading={false} terminal={terminal} onInput={handleConsoleInput} />
                </div>
              </div>
            </div>
          )}

          {/* ── HISTORY TAB ─────────────────────────────────── */}
          {activeTab === 'history' && (
            <div className="h-full overflow-hidden">
              <ExecutionHistory onLoadCode={handleLoadCode} />
            </div>
          )}
        </div>
      </div>
    </div>
  )
}

// ── Small sidebar tab button ─────────────────────────────────────
function SidebarTab({ icon, label, active, onClick }) {
  return (
    <button
      onClick={onClick}
      title={label}
      className={`flex flex-col items-center justify-center w-10 h-10 rounded-lg
                  transition-all duration-150 text-xs gap-1
                  ${active
                    ? 'bg-green-700/30 text-green-400'
                    : 'text-[#585b70] hover:text-[#cdd6f4] hover:bg-[#313244]'
                  }`}
    >
      {icon}
    </button>
  )
}
