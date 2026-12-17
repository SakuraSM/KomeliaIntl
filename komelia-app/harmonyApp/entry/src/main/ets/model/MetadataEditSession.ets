// Capture raw editable values, including locks, before conversion to Komga payloads.
@Observed
export class MetadataEditSession {
  ready: boolean = false;
  saving: boolean = false;
  private original: string = '';

  loaded(values: string): void {
    this.original = values;
    this.ready = true;
  }

  changed(values: string): boolean {
    return this.ready && this.original !== values;
  }

  beginSave(values: string): boolean {
    if (this.saving || !this.changed(values)) return false;
    this.saving = true;
    return true;
  }
}
