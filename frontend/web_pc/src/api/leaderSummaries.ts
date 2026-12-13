import { userApi, type UserSummary } from '@/api'
import { hasPermission } from '@/utils/permission'

export async function leaderSummaries(ids: (number | undefined)[]) {
  const users = new Map<number, UserSummary>()
  if (!hasPermission('user:info')) return users
  const unique = [...new Set(ids.filter((id): id is number => !!id))]
  for (let i = 0; i < unique.length; i += 100) {
    const batch = await userApi.summaries(unique.slice(i, i + 100)).catch(() => [])
    for (const user of batch) users.set(user.id, user)
  }
  return users
}

export async function withDepartmentLeaders(rows: any[]) {
  const users = await leaderSummaries(rows.flatMap((row) => [row.managerUserId, row.viceManagerUserId]))
  return rows.map((row) => ({
    ...row,
    _leaderUser: users.get(row.managerUserId),
    _viceLeaderUser: users.get(row.viceManagerUserId),
  }))
}
