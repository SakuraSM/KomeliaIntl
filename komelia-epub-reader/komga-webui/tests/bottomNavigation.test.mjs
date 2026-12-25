import assert from 'node:assert/strict'
import {readFile} from 'node:fs/promises'
import {test} from 'node:test'
import ts from 'typescript'

const rawSource = await readFile(new URL('../src/functions/bottomNavigation.ts', import.meta.url), 'utf8')
const compiled = ts.transpileModule(rawSource, {compilerOptions: {module: ts.ModuleKind.ESNext}}).outputText
const {resolveBottomNavigationState} = await import(
  `data:text/javascript;base64,${Buffer.from(compiled).toString('base64')}`
)

test('LTR multi-chapter navigation disables boundary arrows only at first and last chapter', () => {
  assert.deepEqual(
    resolveBottomNavigationState({currentResource: 0, totalResources: 5, isRtl: false, isLoading: false}),
    {leftAction: 'previous_chapter', rightAction: 'next_chapter', leftDisabled: true, rightDisabled: false},
  )
  assert.deepEqual(
    resolveBottomNavigationState({currentResource: 2, totalResources: 5, isRtl: false, isLoading: false}),
    {leftAction: 'previous_chapter', rightAction: 'next_chapter', leftDisabled: false, rightDisabled: false},
  )
  assert.deepEqual(
    resolveBottomNavigationState({currentResource: 4, totalResources: 5, isRtl: false, isLoading: false}),
    {leftAction: 'previous_chapter', rightAction: 'next_chapter', leftDisabled: false, rightDisabled: true},
  )
})

test('RTL multi-chapter navigation mirrors actions and boundary disabled states', () => {
  assert.deepEqual(
    resolveBottomNavigationState({currentResource: 0, totalResources: 5, isRtl: true, isLoading: false}),
    {leftAction: 'next_chapter', rightAction: 'previous_chapter', leftDisabled: false, rightDisabled: true},
  )
  assert.deepEqual(
    resolveBottomNavigationState({currentResource: 4, totalResources: 5, isRtl: true, isLoading: false}),
    {leftAction: 'next_chapter', rightAction: 'previous_chapter', leftDisabled: true, rightDisabled: false},
  )
})

test('single-chapter books fall back to enabled page navigation in both directions', () => {
  assert.deepEqual(
    resolveBottomNavigationState({currentResource: 0, totalResources: 1, isRtl: false, isLoading: false}),
    {leftAction: 'previous_page', rightAction: 'next_page', leftDisabled: false, rightDisabled: false},
  )
  assert.deepEqual(
    resolveBottomNavigationState({currentResource: 0, totalResources: 0, isRtl: true, isLoading: false}),
    {leftAction: 'next_page', rightAction: 'previous_page', leftDisabled: false, rightDisabled: false},
  )
})

test('loading disables both bottom navigation arrows', () => {
  assert.deepEqual(
    resolveBottomNavigationState({currentResource: 2, totalResources: 5, isRtl: false, isLoading: true}),
    {leftAction: 'previous_chapter', rightAction: 'next_chapter', leftDisabled: true, rightDisabled: true},
  )
  assert.deepEqual(
    resolveBottomNavigationState({currentResource: 0, totalResources: 1, isRtl: false, isLoading: true}),
    {leftAction: 'previous_page', rightAction: 'next_page', leftDisabled: true, rightDisabled: true},
  )
})
