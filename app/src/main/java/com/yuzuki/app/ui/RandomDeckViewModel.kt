package com.yuzuki.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yuzuki.app.data.AppContainer
import com.yuzuki.app.data.FilterCond
import com.yuzuki.app.data.Work
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 随机推荐的独立数据源（2026-12-27 拆分）。
 *
 * 之前随机模式复用库列表的 `LibraryListViewModel.items` 与条件指纹，导致进入 / 退出随机时
 * 库列表被清空、重新请求并强制回顶，浮层下面会「闪一下」。现在随机推荐单独持有自己的
 * 每批 10 个数据与加载状态，开关浮层完全不触碰库列表的数据、指纹和滚动位置。
 *
 * - [startBatch]：进入随机 / 换批（epoch 变化）时清空旧数据并请求首批 10 个；
 * - [loadMore]：滑到当前最后一张（第 10、20、30… 张）时追加 10 个；
 * - [clear]：退出随机时释放；
 * - 同一 epoch 重复调用 [startBatch] 不会重新请求（切 Tab 回来保留已加载内容）。
 */
class RandomDeckViewModel : ViewModel() {
    var items by mutableStateOf<List<Work>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var endReached by mutableStateOf(false)
        private set

    /** 首批（reset）请求失败的错误信息；有内容时只影响空态。 */
    var error by mutableStateOf<String?>(null)
        private set

    /** 追加下一批失败的信息：置位后不自动重试（避免原地死循环），由用户点「下一个」重试。 */
    var loadMoreError by mutableStateOf<String?>(null)
        private set

    /** 当前数据属于哪一次随机批次（[LibraryState.randomEpoch]）；null = 未加载。 */
    var loadedEpoch by mutableStateOf<Int?>(null)
        private set

    private var loadJob: Job? = null
    private var generation = 0

    fun startBatch(epoch: Int, query: String, conds: List<FilterCond>) {
        if (loadedEpoch == epoch) return
        loadJob?.cancel()
        generation++
        loadedEpoch = epoch
        items = emptyList()
        endReached = false
        error = null
        loadMoreError = null
        request(reset = true, epoch = epoch, query = query, conds = conds)
    }

    /** 首批加载失败后点「重试」。 */
    fun retry(epoch: Int, query: String, conds: List<FilterCond>) {
        if (loadedEpoch != epoch || loading) return
        error = null
        request(reset = true, epoch = epoch, query = query, conds = conds)
    }

    /** 追加下一批 10 个；正在请求 / 已抽干 / 批次不匹配时忽略。 */
    fun loadMore(epoch: Int, query: String, conds: List<FilterCond>) {
        if (loadedEpoch != epoch || loading || endReached) return
        loadMoreError = null
        request(reset = false, epoch = epoch, query = query, conds = conds)
    }

    /** 退出随机：清掉数据与在途请求（下次进入 epoch 已变化，会重新拉首批 10 个）。 */
    fun clear() {
        loadJob?.cancel()
        loadJob = null
        generation++
        loadedEpoch = null
        items = emptyList()
        loading = false
        endReached = false
        error = null
        loadMoreError = null
    }

    private fun request(reset: Boolean, epoch: Int, query: String, conds: List<FilterCond>) {
        val gen = ++generation
        loading = true
        if (reset) error = null
        loadJob = viewModelScope.launch {
            try {
                val incoming = AppContainer.api.randomWorks(query, conds, RandomDeckSpec.PAGE_SIZE).getOrThrow()
                if (gen != generation || loadedEpoch != epoch) return@launch
                if (reset) {
                    items = incoming
                    endReached = incoming.isEmpty()
                } else {
                    // 后端公平随机一轮内不重复；跨轮重抽可能与已展示重复，按 rj 去重
                    val seen = items.mapTo(HashSet()) { it.rjCode }
                    val fresh = incoming.filter { seen.add(it.rjCode) }
                    items = items + fresh
                    // 请求为空 / 全是重复（本轮已抽干）就停止继续翻页，避免原地反复请求
                    endReached = incoming.isEmpty() || fresh.isEmpty()
                }
                error = null
                loadMoreError = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (cause: Exception) {
                if (gen != generation || loadedEpoch != epoch) return@launch
                val message = cause.message ?: "加载失败"
                if (reset) error = message else loadMoreError = message
            } finally {
                if (gen == generation) loading = false
            }
        }
    }
}
