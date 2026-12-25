export type BottomNavAction =
  | 'previous_chapter'
  | 'next_chapter'
  | 'previous_page'
  | 'next_page'

export interface BottomNavigationInput {
  currentResource: number
  totalResources: number
  isRtl: boolean
  isLoading: boolean
}

export interface BottomNavigationState {
  leftAction: BottomNavAction
  rightAction: BottomNavAction
  leftDisabled: boolean
  rightDisabled: boolean
}

export function resolveBottomNavigationState(input: BottomNavigationInput): BottomNavigationState {
  const isMultiChapter = input.totalResources > 1
  if (!isMultiChapter) {
    return {
      leftAction: input.isRtl ? 'next_page' : 'previous_page',
      rightAction: input.isRtl ? 'previous_page' : 'next_page',
      leftDisabled: input.isLoading,
      rightDisabled: input.isLoading,
    }
  }

  const canGoPreviousChapter = !input.isLoading && input.currentResource > 0
  const canGoNextChapter = !input.isLoading && input.currentResource < input.totalResources - 1
  return {
    leftAction: input.isRtl ? 'next_chapter' : 'previous_chapter',
    rightAction: input.isRtl ? 'previous_chapter' : 'next_chapter',
    leftDisabled: input.isRtl ? !canGoNextChapter : !canGoPreviousChapter,
    rightDisabled: input.isRtl ? !canGoPreviousChapter : !canGoNextChapter,
  }
}
