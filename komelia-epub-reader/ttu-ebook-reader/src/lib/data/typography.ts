import {BehaviorSubject} from 'rxjs';
import {externalFunctions} from '$lib/external';
import {
  DEFAULT_TYPOGRAPHY_STATE,
  normalizeTypographyState,
  type EpubTypographyPatch,
  type EpubTypographyState,
} from '../../../../shared/typography.mjs';

export const typographyState$ = new BehaviorSubject<EpubTypographyState>({...DEFAULT_TYPOGRAPHY_STATE});

export async function refreshTypographyState(): Promise<EpubTypographyState> {
  const next = await externalFunctions.getEpubTypographySettings();
  typographyState$.next(next);
  return next;
}

export async function updateTypographyState(patch: EpubTypographyPatch): Promise<EpubTypographyState> {
  const optimistic = normalizeTypographyState({
    ...typographyState$.getValue(),
    ...patch,
  });
  typographyState$.next(optimistic);
  const committed = await externalFunctions.updateEpubTypographySettings(patch);
  const normalized = normalizeTypographyState({...optimistic, ...committed});
  typographyState$.next(normalized);
  return normalized;
}
