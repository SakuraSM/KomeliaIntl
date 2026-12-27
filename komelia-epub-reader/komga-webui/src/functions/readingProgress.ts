import type {R2Progression} from '@/types/readium'

// One writer per publication. Persist at most one in-flight and one newer location.
export class ReadingProgressWriter {
  private pending?: R2Progression
  private running?: Promise<void>
  private saved?: string

  constructor(private readonly write: (progress: R2Progression) => Promise<void>) {}

  offer(progress: R2Progression): void {
    this.pending = progress
    if (!this.running) {
      void this.flush().catch(() => {
        // Keep the newest position for the next update or explicit exit retry.
      })
    }
  }

  async flush(): Promise<void> {
    while (this.pending) {
      if (!this.running) {
        this.running = this.drain().finally(() => {
          this.running = undefined
        })
      }
      await this.running
    }
    await this.running
  }

  private async drain(): Promise<void> {
    while (this.pending) {
      const next = this.pending
      const key = JSON.stringify(next.locator)
      if (key !== this.saved) {
        try {
          await this.write(next)
          this.saved = key
        } catch (error) {
          if (this.pending === next) throw error
        }
      }
      if (this.pending === next) this.pending = undefined
    }
  }
}
