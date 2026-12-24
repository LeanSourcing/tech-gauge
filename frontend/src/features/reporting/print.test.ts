import { describe, expect, test } from 'vitest'
import layout from '../../app/AppLayout.module.css?raw'
import global from '../../index.css?raw'
import badge from '../../shared/components/StatusBadge.module.css?raw'
import report from './reporting.module.css?raw'

/** The stylesheet without comments, line breaks and repeated spaces. */
function flat(css: string): string {
  return css.replace(/\/\*[\s\S]*?\*\//g, '').replace(/\s+/g, ' ')
}

/** The print rules of a stylesheet. */
function printRules(css: string): string {
  const text = flat(css)
  const start = text.indexOf('@media print')
  expect(start).toBeGreaterThanOrEqual(0)
  return text.slice(start)
}

/*
 * jsdom does not apply print styles, so the rules that make the PDF (RPT F2, F4) are checked as written; the developer
 * checks the print preview in the browser.
 */
describe('the print styles', () => {
  test('leave out what only makes sense on screen, and show what only makes sense on paper', () => {
    const rules = printRules(global)
    expect(rules).toContain('.no-print, .skip-link { display: none !important; }')
    expect(rules).toContain('.print-only { display: block; }')
    expect(flat(global)).toContain('.print-only { display: none; }')
  })

  test('print black on white with margins, links as text, and whole tables with their header on every page', () => {
    const rules = printRules(global)
    expect(flat(global)).toContain('@page { margin: 15mm; }')
    expect(rules).toContain('box-shadow: none !important;')
    expect(rules).toContain('a { color: inherit; text-decoration: none; }')
    expect(rules).toContain('table { display: table; overflow: visible; border-radius: 0;')
    expect(rules).toContain('thead { display: table-header-group; }')
    expect(rules).toContain('tr { break-inside: avoid; }')
  })

  test('keep the narrow-screen layouts off paper, where the page is as narrow', () => {
    expect(flat(global)).toContain('@media screen and (width <= 56rem) { table { display: block; overflow-x: auto; } }')
    expect(flat(layout)).toContain('@media screen and (width <= 56rem)')
    expect(flat(global) + flat(layout)).not.toMatch(/@media \(width/)
  })

  test('leave out the navigation and the account, and give the page the whole width', () => {
    const rules = printRules(layout)
    expect(rules).toContain('.sidebar { display: none; }')
    expect(rules).toContain('.main { width: auto; max-width: none; padding: 0; }')
  })

  test('start the evaluations of a report with their heading on a new page, each one on its own, and keep badges visible', () => {
    const rules = printRules(report)
    expect(rules).toContain('.evaluations { break-before: page; }')
    expect(rules).toContain('.evaluation + .evaluation { break-before: page; }')
    expect(printRules(badge)).toContain('.badge { border-color: currentcolor; }')
  })
})
