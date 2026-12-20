const open = new Set<FakeBroadcastChannel>()

/**
 * An in-memory `BroadcastChannel` for tests: delivers asynchronously to the other open channels of the same name in
 * this test file only. Real channels could reach test files running in parallel.
 */
export class FakeBroadcastChannel {
  readonly name: string
  onmessage: ((event: MessageEvent) => void) | null = null
  private closed = false

  constructor(name: string) {
    this.name = name
    open.add(this)
  }

  postMessage(message: unknown): void {
    if (this.closed) {
      throw new DOMException('The channel is closed.', 'InvalidStateError')
    }
    const data = structuredClone(message)
    for (const other of open) {
      if (other !== this && other.name === this.name) {
        setTimeout(() => {
          if (!other.closed) {
            other.onmessage?.(new MessageEvent('message', { data }))
          }
        }, 0)
      }
    }
  }

  close(): void {
    this.closed = true
    open.delete(this)
  }
}

/** The channels of the given name that are open, for checks that a channel was closed. */
export function openChannels(name: string): number {
  return [...open].filter((channel) => channel.name === name).length
}
