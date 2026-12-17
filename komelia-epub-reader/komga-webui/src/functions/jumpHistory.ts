import type {Locator} from '@d-i-t-a/reader'

export class KomgaJumpHistory {
  private readonly autoDismissAfterTurns: number
  private savedLocator: Locator | null = null
  private lastObservedKey: string | null = null
  private turnsSinceJump = 0

  constructor(autoDismissAfterTurns = 12) {
    this.autoDismissAfterTurns = autoDismissAfterTurns
  }

  get returnLocator(): Locator | null {
    return this.savedLocator
  }

  recordJump(fromLocator: Locator | undefined, targetHref?: string): Locator | null {
    if (!fromLocator?.href) return this.savedLocator
    if (
      targetHref &&
      fromLocator.href === targetHref.split('#', 1)[0] &&
      !targetHref.includes('#')
    ) {
      return this.savedLocator
    }
    this.savedLocator = cloneLocator(fromLocator)
    this.lastObservedKey = null
    this.turnsSinceJump = 0
    return this.savedLocator
  }

  onLocationObserved(location: Locator | undefined): Locator | null {
    if (!this.savedLocator || !location) return this.savedLocator
    const key = locatorKey(location)
    if (this.lastObservedKey && key !== this.lastObservedKey) {
      this.turnsSinceJump += 1
      if (this.turnsSinceJump >= this.autoDismissAfterTurns) {
        this.clear()
        return null
      }
    }
    this.lastObservedKey = key
    return this.savedLocator
  }

  consumeReturn(): Locator | null {
    const target = this.savedLocator
    this.clear()
    return target
  }

  dismiss(): void {
    this.clear()
  }

  reset(): void {
    this.savedLocator = null
    this.lastObservedKey = null
    this.turnsSinceJump = 0
  }

  private clear(): void {
    this.savedLocator = null
    this.turnsSinceJump = 0
  }
}

function locatorKey(locator: Locator): string {
  const progression = locator.locations?.progression ?? ''
  const position = locator.locations?.position ?? ''
  return `${locator.href}|${progression}|${position}`
}

function cloneLocator(locator: Locator): Locator {
  return {
    ...locator,
    locations: locator.locations ? {...locator.locations} : undefined,
  } as Locator
}
