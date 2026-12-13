import request from './request'

export type FestivalMotion = 'light' | 'static'

export interface FestivalTheme {
  ornamentIds: string[]
  motion: FestivalMotion
  greeting: string
}

export interface FestivalPreset {
  id: string
  name: string
  theme: FestivalTheme
}

export interface FestivalSchedule {
  id: number
  presetId: string
  theme: FestivalTheme
  startsAt: string
  endsAt: string | null
  canceledAt: string | null
}

interface FestivalActive {
  source: 'manual' | 'automatic'
  scheduleId: number | null
  presetId: string
  theme: FestivalTheme
  startsAt: string
  endsAt: string | null
}

interface PublicFestivalState {
  theme: FestivalTheme | null
  serverTime: string
  nextChangeAt: string | null
}

export interface AdminFestivalState {
  version: number
  autoEnabled: boolean
  forceOff: boolean
  current: FestivalActive | null
  whenEnabled: FestivalActive | null
  nextChangeAt: string | null
  automatic: FestivalActive | null
  nextAutomaticChangeAt: string | null
  lastOperator: string | null
  serverTime: string
  upcoming: FestivalSchedule[]
  history: FestivalSchedule[]
  presets: FestivalPreset[]
  ornaments: { id: string; name: string }[]
}

export interface FestivalDraft extends FestivalTheme {
  presetId: string
  startsAt: string | null
  endsAt: string | null
}

const adminPath = '/home-hero-festivals'
const background = { silent: true, background: true, retry: 0, timeout: 5000 }
const mutation = { silent: true, timeout: 8000 }

export const homeHeroFestivalsApi = {
  publicState(signal: AbortSignal): Promise<PublicFestivalState> {
    const config = { ...background, signal, redirectOnUnauthorized: false }
    return request.get('/site/home-hero-festival', config)
  },
  adminState(signal: AbortSignal): Promise<AdminFestivalState> {
    return request.get(adminPath, { ...background, signal })
  },
  changeSettings(version: number, settings: { autoEnabled?: boolean; forceOff?: boolean }) {
    return request.patch(`${adminPath}/settings`, { version, ...settings }, mutation)
  },
  publish(version: number, immediate: boolean, schedule: FestivalDraft) {
    return request.post(`${adminPath}/schedules`, { version, immediate, schedule }, mutation)
  },
  update(version: number, id: number, schedule: FestivalDraft) {
    return request.patch(`${adminPath}/schedules/${id}`, { version, schedule }, mutation)
  },
  cancel(version: number, id: number) {
    return request.patch(`${adminPath}/schedules/${id}`, { version, cancel: true }, mutation)
  },
}
