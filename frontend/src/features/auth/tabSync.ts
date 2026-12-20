/**
 * Keeps the open tabs of this browser in step with logins and logouts (FRN-05). Messages are only event names: any
 * script of the origin can listen, so they never carry tokens or user data.
 */

export const TAB_EVENTS = ['logged-in', 'logged-out', 'login-ended'] as const
export type TabEvent = (typeof TAB_EVENTS)[number]

const CHANNEL_NAME = 'techgauge-auth'

/** The part of `BroadcastChannel` used here; replaceable in tests. */
export interface TabChannel {
  postMessage: (message: unknown) => void
  onmessage: ((event: MessageEvent) => void) | null
  close: () => void
}

function openBroadcastChannel(): TabChannel | null {
  return typeof BroadcastChannel === 'undefined' ? null : new BroadcastChannel(CHANNEL_NAME)
}

let channel: TabChannel | null = null

function isTabEvent(value: unknown): value is TabEvent {
  return typeof value === 'string' && (TAB_EVENTS as readonly string[]).includes(value)
}

/**
 * Listens for the events of the other tabs until the returned function is called. Without `BroadcastChannel` the tab
 * neither sends nor receives anything and works on its own, as before FRN-05.
 */
export function connectTabs(onEvent: (event: TabEvent) => void, open: () => TabChannel | null = openBroadcastChannel): () => void {
  const opened = open()
  channel = opened
  if (opened) {
    opened.onmessage = (message) => {
      if (isTabEvent(message.data)) {
        onEvent(message.data)
      }
    }
  }
  return () => {
    opened?.close()
    if (channel === opened) {
      channel = null
    }
  }
}

/** Tells the other tabs; a tab does not receive its own messages. */
export function announce(event: TabEvent): void {
  channel?.postMessage(event)
}
