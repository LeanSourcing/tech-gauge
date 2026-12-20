import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterEach, beforeEach, vi } from 'vitest'
import { resetSessionForTests } from '../features/auth/session'
import { FakeBroadcastChannel } from './fakeBroadcastChannel'

// jsdom has no modal dialogs: just enough of them for ConfirmDialog. Escape is simulated with a `cancel` event.
if (!HTMLDialogElement.prototype.showModal) {
  HTMLDialogElement.prototype.showModal = function showModal(this: HTMLDialogElement) {
    this.setAttribute('open', '')
  }
  HTMLDialogElement.prototype.close = function close(this: HTMLDialogElement) {
    this.removeAttribute('open')
  }
}

// Tabs talk through an in-memory channel, so that test files running in parallel never reach each other
beforeEach(() => {
  vi.stubGlobal('BroadcastChannel', FakeBroadcastChannel)
})

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
  resetSessionForTests()
})
