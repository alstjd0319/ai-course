package com.example.appusagemanager

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var btnPermission: Button
    private lateinit var layoutPermissionRequest: LinearLayout
    private lateinit var layoutMainContent: LinearLayout
    private lateinit var rvAppUsage: RecyclerView
    private lateinit var btnSortTime: Button
    private lateinit var btnSortRecent: Button
    private lateinit var btnFilterUnused: Button
    private lateinit var layoutEmpty: LinearLayout

    private lateinit var usageEngine: AppUsageEngine
    private lateinit var adapter: AppUsageAdapter
    private val fullAppList = mutableListOf<AppUsageInfo>() // 전체 리스트 보관용
    private var isFilteringUnused = false
    private var isSortedByRecent = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        initViews()
        setupRecyclerView()
        setupSortButtons()
        
        // Engine 초기화
        usageEngine = AppUsageEngine(
            context = this,
            packageManager = packageManager,
            usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        )

        // 1. 앱 실행 시 권한 상태 확인
        checkUsageStatsPermission()

        // 2. 권한 요청 버튼 클릭 시 설정 화면으로 이동
        btnPermission.setOnClickListener {
            requestUsageStatsPermission()
        }
    }

    private fun initViews() {
        tvStatus = findViewById(R.id.tv_status)
        btnPermission = findViewById(R.id.btn_permission)
        layoutPermissionRequest = findViewById(R.id.layout_permission_request)
        layoutMainContent = findViewById(R.id.layout_main_content)
        rvAppUsage = findViewById(R.id.rv_app_usage)
        btnSortTime = findViewById(R.id.btn_sort_time)
        btnSortRecent = findViewById(R.id.btn_sort_recent)
        btnFilterUnused = findViewById(R.id.btn_filter_unused)
        layoutEmpty = findViewById(R.id.layout_empty)
    }

    private fun setupRecyclerView() {
        adapter = AppUsageAdapter(emptyList()) { appInfo ->
            // 4단계: 앱 상세 정보 페이지 이동 구현
            openAppSettings(appInfo.packageName)
        }
        rvAppUsage.layoutManager = LinearLayoutManager(this)
        rvAppUsage.adapter = adapter
    }

    /**
     * 앱의 상세 정보(삭제 포함) 설정 화면으로 이동합니다.
     */
    private fun openAppSettings(packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = android.net.Uri.parse("package:$packageName")
        }
        startActivity(intent)
    }

    private fun setupSortButtons() {
        btnSortTime.setOnClickListener {
            sortListByTime()
        }
        btnSortRecent.setOnClickListener {
            sortListByRecent()
        }
        btnFilterUnused.setOnClickListener {
            toggleUnusedFilter()
        }
    }

    /**
     * 미사용 앱 필터링 토글 기능
     */
    private fun toggleUnusedFilter() {
        isFilteringUnused = !isFilteringUnused
        btnFilterUnused.text = if (isFilteringUnused) "전체보기" else "미사용앱"
        refreshList()
        rvAppUsage.scrollToPosition(0)
    }

    /**
     * 사용자의 Usage Stats(앱 사용 통계) 권한 보유 여부를 확인합니다.
     */
    private fun checkUsageStatsPermission() {
        val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            android.os.Process.myUid(),
            packageName
        )

        if (mode == AppOpsManager.MODE_ALLOWED) {
            showMainContent()
        } else {
            showPermissionRequest()
        }
    }

    private fun showPermissionRequest() {
        layoutPermissionRequest.visibility = View.VISIBLE
        layoutMainContent.visibility = View.GONE
        tvStatus.text = "앱 사용 기록을 보기 위해 권한 승인이 필요합니다."
        btnPermission.visibility = View.VISIBLE
    }

    private fun showMainContent() {
        layoutPermissionRequest.visibility = View.GONE
        layoutMainContent.visibility = View.VISIBLE
        
        // 2단계: 실제 엔진을 사용하여 데이터 로드
        loadRealData()
    }

    private fun loadRealData() {
        try {
            // 최근 7일간의 데이터를 가져옴
            val data = usageEngine.getAppUsageList(days = 7)
            fullAppList.clear()
            fullAppList.addAll(data)
            refreshList()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * 전체 목록에 현재 필터와 정렬을 적용해 화면을 갱신합니다.
     * 매번 새 리스트를 만들어 넘겨야 어댑터의 DiffUtil이 변경 사항을 감지할 수 있습니다.
     */
    private fun refreshList() {
        val filtered = if (isFilteringUnused) {
            fullAppList.filter { it.totalUsageTimeMillis <= 0 }
        } else {
            fullAppList
        }
        val displayed = if (isSortedByRecent) {
            filtered.sortedByDescending { it.lastUsedTimeMillis }
        } else {
            filtered.sortedByDescending { it.totalUsageTimeMillis }
        }
        adapter.updateData(displayed)

        layoutEmpty.visibility = if (displayed.isEmpty()) View.VISIBLE else View.GONE
        rvAppUsage.visibility = if (displayed.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun sortListByTime() {
        // 사용 시간 내림차순 (많이 쓴 순)
        isSortedByRecent = false
        refreshList()
        rvAppUsage.scrollToPosition(0)
    }

    private fun sortListByRecent() {
        // 최근 사용 시점 내림차순 (최근에 쓴 순)
        isSortedByRecent = true
        refreshList()
        rvAppUsage.scrollToPosition(0)
    }

    /**
     * 시스템의 '사용정보 접근 권한' 설정 화면으로 사용자를 이동시킵니다.
     */
    private fun requestUsageStatsPermission() {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        startActivity(intent)
    }

    override fun onResume() {
        super.onResume()
        checkUsageStatsPermission()
    }
}
