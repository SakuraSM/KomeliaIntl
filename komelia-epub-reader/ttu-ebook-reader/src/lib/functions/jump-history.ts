export class TtuJumpHistory {
  private readonly minJumpChars: number;
  private readonly autoDismissAfterTurns: number;
  private returnCharCount: number | null = null;
  private lastObservedCharCount: number | null = null;
  private turnsSinceJump = 0;

  constructor(minJumpChars = 250, autoDismissAfterTurns = 12) {
    this.minJumpChars = minJumpChars;
    this.autoDismissAfterTurns = autoDismissAfterTurns;
  }

  get targetCharCount(): number | null {
    return this.returnCharCount;
  }

  recordJump(fromCharCount: number, toCharCount: number, force = false): number | null {
    if (fromCharCount < 0 || toCharCount < 0) {
      return this.returnCharCount;
    }
    if (!force && Math.abs(toCharCount - fromCharCount) < this.minJumpChars) {
      return this.returnCharCount;
    }
    this.returnCharCount = fromCharCount;
    this.lastObservedCharCount = toCharCount;
    this.turnsSinceJump = 0;
    return this.returnCharCount;
  }

  onProgressObserved(currentCharCount: number): number | null {
    if (this.returnCharCount === null) {
      this.lastObservedCharCount = currentCharCount;
      return null;
    }
    const prev = this.lastObservedCharCount;
    this.lastObservedCharCount = currentCharCount;
    if (Math.abs(currentCharCount - this.returnCharCount) <= 30 && this.turnsSinceJump > 0) {
      this.clear();
      return null;
    }
    if (prev !== null && prev !== currentCharCount) {
      const delta = Math.abs(currentCharCount - prev);
      if (delta > 0 && delta < this.minJumpChars * 3) {
        this.turnsSinceJump += 1;
        if (this.turnsSinceJump >= this.autoDismissAfterTurns) {
          this.clear();
          return null;
        }
      }
    }
    return this.returnCharCount;
  }

  consumeReturn(): number | null {
    const target = this.returnCharCount;
    this.clear();
    return target;
  }

  dismiss(): void {
    this.clear();
  }

  reset(): void {
    this.returnCharCount = null;
    this.lastObservedCharCount = null;
    this.turnsSinceJump = 0;
  }

  private clear(): void {
    this.returnCharCount = null;
    this.turnsSinceJump = 0;
  }
}
