/** `ChangeStatusRequest` from the backend: activates or deactivates an item; items are never deleted. */
export interface ChangeStatusRequest {
  active: boolean
  version: number
}
