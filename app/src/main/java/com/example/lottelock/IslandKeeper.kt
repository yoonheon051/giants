package com.example.lottelock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * 아일랜드가 사라졌을 때 되살리기.
 *  - 시스템이 앱을 종료하면 오버레이 창도 같이 사라진다 → 15분마다 확인해서 다시 띄움 ([IslandKeeperWorker])
 *  - 휴대폰을 재부팅하거나 앱을 업데이트하면 → 바로 다시 띄움 ([BootReceiver])
 */
class IslandKeeperWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    /** 네트워크 없이 저장된 경기로 다시 띄우기만 함 (아일랜드를 껐으면 이 작업도 멈춤) */
    override fun doWork(): Result {
        if (Prefs(applicationContext).islandOn) IslandController.sync(applicationContext)
        else cancel(applicationContext)
        return Result.success()
    }

    companion object {
        private const val NAME = "island-keeper"

        /** 15분은 WorkManager 주기 작업의 최소 간격 */
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                NAME, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<IslandKeeperWorker>(15, TimeUnit.MINUTES).build(),
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }
    }
}

/**
 * 재부팅·앱 업데이트 직후:
 *  - 아일랜드를 켜 두었으면 저장된 경기로 바로 다시 띄우고
 *  - 결과를 한 번 새로 받아온다. 재부팅하면 예약해 둔 경기 시작 알람이 지워지기 때문에,
 *    다음 3시간 주기 갱신을 기다리지 않고 오늘 경기를 다시 찾아 예약하려는 것.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (Prefs(context).islandOn) {
            IslandController.showIdle(context)
            IslandKeeperWorker.schedule(context)
        }
        UpdateWorker.runNow(context)
    }
}
