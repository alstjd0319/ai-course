package com.example.appusagemanager

import android.app.usage.UsageStats
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable

/**
 * 설치된 앱 목록과 사용 통계를 결합하여 수집하는 엔진 클래스
 */
class AppUsageEngine(
    private val context: Context,
    private val packageManager: PackageManager,
    private val usageStatsManager: UsageStatsManager
) {

    /**
     * 최근 N일 동안의 데이터를 기반으로 앱 사용 정보 리스트를 가져옵니다.
     */
    fun getAppUsageList(days: Int = 7): List<AppUsageInfo> {
        val endTime = System.currentTimeMillis()
        val startTime = endTime - (days.toLong() * 24 * 60 * 60 * 1000)

        // 1. UsageStatsManager로부터 사용 통계 쿼리
        val stats: List<UsageStats> = usageStatsManager.queryUsageStats(
            UsageStatsManager.INTERVAL_DAILY,
            startTime,
            endTime
        )

        // 2. 일별로 나뉜 통계를 패키지명 기준으로 묶음 (아래에서 기간 전체를 합산)
        val statsMap = stats.groupBy { it.packageName }

        // 3. 사용자가 설치한 앱만 순회하며 통계 데이터 결합 (삭제할 수 없는 시스템 앱은 제외)
        val installedApps = packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { it.flags and ApplicationInfo.FLAG_SYSTEM == 0 }
        
        return installedApps.mapNotNull { appInfo ->
            val packageName = appInfo.packageName
            val usageStats = statsMap[packageName]

            // 사용 기록이 아예 없는 앱은 제외하거나 0으로 처리 (여기서는 기록이 있는 앱 위주로 추출)
            // 만약 미사용 앱까지 모두 보여주고 싶다면 filter를 빼고 기본값을 0으로 설정하면 됨
            if (usageStats != null) {
                AppUsageInfo(
                    packageName = packageName,
                    appName = appInfo.loadLabel(packageManager).toString(),
                    icon = appInfo.loadIcon(packageManager),
                    totalUsageTimeMillis = usageStats.sumOf { it.totalTimeInForeground },
                    lastUsedTimeMillis = usageStats.maxOf { it.lastTimeUsed }
                )
            } else {
                // 사용 기록이 없는 앱도 일단 포함시키고 싶다면 (기획서의 '미사용 앱 필터링'을 위해)
                // 사용 시간 0으로 세팅
                AppUsageInfo(
                    packageName = packageName,
                    appName = appInfo.loadLabel(packageManager).toString(),
                    icon = appInfo.loadIcon(packageManager),
                    totalUsageTimeMillis = 0L,
                    lastUsedTimeMillis = 0L
                )
            }
        }.sortedByDescending { it.totalUsageTimeMillis } // 기본적으로 사용 시간순 정렬
    }
}
