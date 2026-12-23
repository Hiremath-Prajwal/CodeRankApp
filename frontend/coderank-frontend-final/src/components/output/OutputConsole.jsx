import { useState, useRef, useEffect } from 'react'
import { Copy, CheckCheck, Terminal, Clock } from 'lucide-react'
import { toast } from 'react-hot-toast'

/**
 * Status badge config - maps backend status to display styles.
 */
const STATUS = {
  SUCCESS:           { label: 'Success',           color: 'text-green-400 bg-green-900/30 border-green-600/40' },
  COMPILATION_ERROR: { label: 'Compilation Error', color: 'text-red-400 bg-red-900/30 border-red-600/40' },
  RUNTIME_ERROR:     { label: 'Runtime Error',     color: 'text-orange-400 bg-orange-900/30 border-orange-600/40' },
  TIMEOUT:           { label: 'Time Limit Exceeded', color: 'text-yellow-400 bg-yellow-900/30 border-yellow-600/40' },
  SYSTEM_ERROR:      { label: 'System Error',      color: 'text-red-500 bg-red-900/30 border-red-600/40' },
}

// Colour of each piece of text in the terminal
const SEGMENT_STYLE = {
  stdout: 'text-[#cdd6f4]',
  stdin:  'text-[#a6e3a1]',   // what the user typed
  stderr: 'text-red-400',
}
const SYSTEM_STYLE = {
  SUCCESS:           'text-green-400',
  TIMEOUT:           'text-yellow-400',
  RUNTIME_ERROR:     'text-orange-400',
  COMPILATION_ERROR: 'text-red-400',
  SYSTEM_ERROR:      'text-red-500',
}

/**
 * OutputConsole - the ONE console of the app. It is also the terminal.
 *
 * Props:
 *   result   - { status, output, error, executionTime }  (finished run, e.g. loaded from history)
 *   loading  - legacy "waiting" flag (kept for compatibility)
 *   terminal - live run: { segments: [{type, text}], running, status, executionTime }
 *   onInput  - called with the line the user typed after pressing Enter
 *
 * While terminal.running is true the user types directly after the last
 * character of output (blinking cursor); Enter sends the line to the program.
 */
export default function OutputConsole({ result, loading, terminal, onInput }) {
  const [copied, setCopied] = useState(false)
  const [pending, setPending] = useState('')      // text typed but not yet sent
  const inputRef = useRef(null)                   // hidden <input> that captures typing
  const bodyRef  = useRef(null)

  const running = !!terminal?.running

  // Keep the view pinned to the newest output / cursor
  useEffect(() => {
    if (bodyRef.current) bodyRef.current.scrollTop = bodyRef.current.scrollHeight
  }, [terminal?.segments, pending])

  // Focus the terminal as soon as a program starts, forget leftovers when it ends
  useEffect(() => {
    if (running) inputRef.current?.focus()
    else setPending('')
  }, [running])

  const handleKeyDown = (e) => {
    if (e.key === 'Enter') {
      e.preventDefault()
      onInput?.(pending)
      setPending('')
    }
  }

  // The text to copy (whole terminal, or output/error of a finished result)
  const terminalText = terminal ? terminal.segments.map(seg => seg.text).join('') : ''
  const copyText = terminal ? terminalText : (result?.output || result?.error || '')

  const handleCopy = async () => {
    if (!copyText) return
    await navigator.clipboard.writeText(copyText)
    setCopied(true)
    toast.success('Copied to clipboard')
    setTimeout(() => setCopied(false), 2000)
  }

  const shown = terminal ?? result                       // what feeds the badge + time
  const statusCfg = shown?.status ? STATUS[shown.status] : null

  return (
    <div className="flex flex-col h-full">

      {/* ── Header ───────────────────────────────────── */}
      <div className="flex items-center justify-between px-4 py-2.5 bg-[#181825] border-b border-[#313244] shrink-0">
        <div className="flex items-center gap-2.5 flex-wrap">
          <div className="flex items-center gap-1.5">
            <Terminal size={14} className="text-[#585b70]" />
            <span className="text-sm font-medium text-[#a6adc8]">Output</span>
          </div>

          {/* Status badge */}
          {statusCfg && (
            <span className={`text-xs px-2 py-0.5 rounded-full border font-medium ${statusCfg.color}`}>
              {statusCfg.label}
            </span>
          )}

          {/* Execution time */}
          {shown?.executionTime && (
            <span className="flex items-center gap-1 text-xs text-[#585b70] font-mono">
              <Clock size={10} />
              {shown.executionTime}
            </span>
          )}
        </div>

        {/* Copy button */}
        <button
          onClick={handleCopy}
          disabled={!copyText}
          className="p-1.5 rounded text-[#585b70] hover:text-[#cdd6f4] hover:bg-[#313244]
                     transition-all disabled:opacity-30 disabled:cursor-not-allowed"
          title="Copy output"
        >
          {copied
            ? <CheckCheck size={14} className="text-green-400" />
            : <Copy size={14} />
          }
        </button>
      </div>

      {/* ── Console body ─────────────────────────────── */}
      <div
        ref={bodyRef}
        onClick={() => running && inputRef.current?.focus()}
        className="relative flex-1 bg-[#11111b] overflow-auto font-mono text-sm p-4"
      >
        {/* Live terminal: output + inline typing */}
        {terminal && (
          <>
            <pre className="whitespace-pre-wrap break-words leading-relaxed">
              {terminal.segments.map((seg, i) => (
                <span
                  key={i}
                  className={seg.type === 'system'
                    ? `${SYSTEM_STYLE[seg.status] || 'text-[#a6adc8]'} font-medium`
                    : SEGMENT_STYLE[seg.type]}
                >
                  {seg.text}
                </span>
              ))}
              {running && (
                <>
                  <span className="text-[#a6e3a1]">{pending}</span>
                  <span className="term-cursor" />
                </>
              )}
            </pre>

            {/* Invisible input: captures typing, paste and IME for the inline cursor above */}
            {running && (
              <input
                ref={inputRef}
                value={pending}
                onChange={(e) => setPending(e.target.value)}
                onKeyDown={handleKeyDown}
                className="absolute opacity-0 pointer-events-none w-px h-px left-0 top-0"
                autoComplete="off"
                autoCorrect="off"
                autoCapitalize="off"
                spellCheck={false}
                aria-label="Program input"
              />
            )}
          </>
        )}

        {/* Loading state - bouncing dots */}
        {!terminal && loading && (
          <div className="flex items-center gap-3 text-[#585b70]">
            <div className="flex gap-1">
              <span className="w-2 h-2 bg-green-500 rounded-full dot-1" />
              <span className="w-2 h-2 bg-green-500 rounded-full dot-2" />
              <span className="w-2 h-2 bg-green-500 rounded-full dot-3" />
            </div>
            <span className="text-xs">Running code inside Docker container...</span>
          </div>
        )}

        {/* Empty state */}
        {!terminal && !loading && !result && (
          <div className="text-[#45475a] text-xs select-none">
            <p>$ Run your code to see output here</p>
            <p className="mt-1 text-[#313244]">Execution happens in an isolated Docker container.</p>
          </div>
        )}

        {/* Output / Error */}
        {!terminal && !loading && result && (
          <>
            {result.output && (
              <pre className="text-[#cdd6f4] whitespace-pre-wrap break-words leading-relaxed">
                {result.output}
              </pre>
            )}
            {result.error && (
              <pre className="text-red-400 whitespace-pre-wrap break-words leading-relaxed mt-2">
                {result.error}
              </pre>
            )}
          </>
        )}
      </div>
    </div>
  )
}
