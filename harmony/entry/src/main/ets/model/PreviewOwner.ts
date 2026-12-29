/** Owns a generated resource independently of the UI binding that renders it. */
export class PreviewOwner<T> {
  private current: T | undefined = undefined;
  private release: (resource: T) => Promise<void>;

  constructor(release: (resource: T) => Promise<void>) {
    this.release = release;
  }

  /** The caller hands over each newly generated resource, even if its request is now stale. */
  accept(resource: T, isCurrent: boolean): boolean {
    if (!isCurrent) {
      this.releaseSafely(resource);
      return false;
    }
    this.clear();
    this.current = resource;
    return true;
  }

  clear(): void {
    const previous = this.current;
    this.current = undefined;
    if (previous !== undefined) {
      this.releaseSafely(previous);
    }
  }

  private async releaseSafely(resource: T): Promise<void> {
    try {
      await this.release(resource);
    } catch (_) {
      // The ownership has already been dropped. Never retry or log potentially sensitive data.
    }
  }
}
