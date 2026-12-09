import request from './request'

export interface CampusPhoto {
  id: number
  url: string
  originalName: string
}

export interface CampusBuildingDetail {
  buildingId: string
  buildingName: string
  description: string | null
  photos: CampusPhoto[]
}

export type CampusSubmissionStatus = 'pending' | 'approved' | 'rejected' | 'hidden'
export interface CampusSubmitter {
  studentId: string
  realName: string
  phone: string
}

export interface CampusSubmission {
  id: number
  buildingId: string
  buildingName: string
  authorName: string
  studentId: string | null
  phone: string | null
  description: string | null
  replaceDescription: boolean
  status: CampusSubmissionStatus
  reviewReason: string | null
  createdAt: string
  reviewedAt: string | null
  photos: CampusPhoto[]
  removedPhotos: CampusPhoto[]
}

export interface CampusSubmissionPage {
  list: CampusSubmission[]
  total: number
  page: number
  pageSize: number
}

export const campusBuildingApi = {
  detail(id: string | number, signal?: AbortSignal): Promise<CampusBuildingDetail> {
    return request.get(`/site/campus-buildings/${encodeURIComponent(id)}`, { signal })
  },
  submit(
    id: string | number,
    submitter: CampusSubmitter,
    description: string,
    replaceDescription: boolean,
    photos: File[],
    removedPhotoIds: number[],
  ): Promise<number> {
    const form = new FormData()
    form.append('studentId', submitter.studentId)
    form.append('realName', submitter.realName)
    form.append('phone', submitter.phone)
    form.append('description', description)
    form.append('replaceDescription', String(replaceDescription))
    photos.forEach((photo) => form.append('photos', photo))
    removedPhotoIds.forEach((id) => form.append('removedPhotoIds', String(id)))
    return request.post(`/campus-buildings/${encodeURIComponent(id)}/submissions`, form, {
      timeout: 120000,
    })
  },
  mine(id: string | number, page: number, signal: AbortSignal): Promise<CampusSubmissionPage> {
    const options = {
      params: { page, pageSize: 5 },
      signal,
      redirectOnUnauthorized: false,
      silent: true,
    }
    return request.get(`/campus-buildings/${encodeURIComponent(id)}/submissions/my`, options)
  },
  submissions(params: {
    buildingId?: string
    status?: string
    submissionId?: number
    page: number
    pageSize: number
  }): Promise<CampusSubmissionPage> {
    return request.get('/campus-buildings/admin/submissions', { params })
  },
  review(id: number, action: 'approve' | 'reject' | 'hide', reason: string): Promise<void> {
    return request.post(`/campus-buildings/admin/submissions/${id}/review`, { action, reason })
  },
}

const RECEIPT_PREFIX = 'MAP-'

export function campusSubmissionReceipt(submissionId: number): string {
  return `${RECEIPT_PREFIX}${submissionId}`
}

export function parseCampusSubmissionReceipt(receipt: string): number | undefined {
  const normalized = receipt.trim().toUpperCase()
  const digits = normalized.startsWith(RECEIPT_PREFIX)
    ? normalized.slice(RECEIPT_PREFIX.length)
    : normalized
  const id = Number(digits)
  if (/^[1-9]\d*$/.test(digits) && Number.isSafeInteger(id)) return id
}

export const campusSubmissionLabels: Record<CampusSubmissionStatus, string> = {
  pending: '待审核',
  approved: '已通过',
  rejected: '已驳回',
  hidden: '已下架',
}
