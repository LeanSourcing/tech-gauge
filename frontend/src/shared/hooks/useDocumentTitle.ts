import { useEffect } from 'react'

/**
 * Sets the browser tab's title while the page shows, and puts the previous one back when it leaves. The browser
 * suggests the title as the file name when a page is saved as PDF (RPT F5). Nothing is changed while `title` is null,
 * for example while the page loads. The report is the only page that sets a title; were pages that set titles nested,
 * they would each put back the title they found.
 */
export function useDocumentTitle(title: string | null) {
  useEffect(() => {
    if (title === null) {
      return
    }
    const previous = document.title
    document.title = title
    return () => {
      document.title = previous
    }
  }, [title])
}
