import { describe, expect, test, vi } from 'vitest'
import { announce, connectTabs, type TabChannel } from './tabSync'

function fakeChannel() {
  const channel: TabChannel & { sent: unknown[]; closed: boolean } = {
    sent: [],
    closed: false,
    onmessage: null,
    postMessage(message) {
      channel.sent.push(message)
    },
    close() {
      channel.closed = true
    },
  }
  return channel
}

describe('tabSync', () => {
  test('sends only the event name', () => {
    const channel = fakeChannel()
    const disconnect = connectTabs(() => undefined, () => channel)

    announce('logged-out')

    expect(channel.sent).toEqual(['logged-out'])
    disconnect()
  })

  test('passes on the events of other tabs and ignores anything else', () => {
    const channel = fakeChannel()
    const received = vi.fn()
    const disconnect = connectTabs(received, () => channel)

    for (const data of ['logged-in', 'login-ended', { accessToken: 'secret' }, 'logged-in-as-admin', null]) {
      channel.onmessage?.(new MessageEvent('message', { data }))
    }

    expect(received.mock.calls).toEqual([['logged-in'], ['login-ended']])
    disconnect()
  })

  test('stops sending once disconnected', () => {
    const channel = fakeChannel()
    connectTabs(() => undefined, () => channel)()

    announce('logged-in')

    expect(channel.closed).toBe(true)
    expect(channel.sent).toEqual([])
  })

  test('works on its own where the browser has no BroadcastChannel', () => {
    vi.stubGlobal('BroadcastChannel', undefined)

    const disconnect = connectTabs(() => undefined)

    expect(() => announce('logged-out')).not.toThrow()
    disconnect()
  })
})
