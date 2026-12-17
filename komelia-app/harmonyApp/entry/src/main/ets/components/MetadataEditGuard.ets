import { UIContext } from '@kit.ArkUI';
import { MetadataEditSession } from '../model/MetadataEditSession';

export function leaveMetadataEdit(ui: UIContext, session: MetadataEditSession, values: string,
  leave: () => void): void {
  if (session.saving) return;
  if (!session.changed(values)) {
    leave();
    return;
  }
  ui.showAlertDialog({
    message: $r('app.string.metadata_discard'),
    buttons: [
      { value: $r('app.string.cancel'), action: () => {} },
      { value: $r('app.string.discard'), fontColor: $r('app.color.error'), action: leave }
    ]
  });
}
