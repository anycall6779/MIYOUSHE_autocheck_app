package com.miyoushe.checkin.adapter

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.materialswitch.MaterialSwitch
import com.miyoushe.checkin.R
import com.miyoushe.checkin.api.models.CheckinResult
import com.miyoushe.checkin.api.models.CheckinStatus
import com.miyoushe.checkin.util.Constants

/**
 * 게임 카드 RecyclerView 어댑터
 */
class GameCardAdapter(
    private val games: List<Constants.GameInfo>,
    private val enabledStates: MutableMap<String, Boolean>,
    private val onToggle: (String, Boolean) -> Unit
) : RecyclerView.Adapter<GameCardAdapter.ViewHolder>() {

    private val results = mutableMapOf<String, MutableList<CheckinResult>>()

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvGameIcon: TextView = view.findViewById(R.id.tvGameIcon)
        val tvGameName: TextView = view.findViewById(R.id.tvGameName)
        val tvGameStatus: TextView = view.findViewById(R.id.tvGameStatus)
        val switchGame: MaterialSwitch = view.findViewById(R.id.switchGame)
        val layoutGameHeader: View = view.findViewById(R.id.layoutGameHeader)
        val layoutGameDetails: LinearLayout = view.findViewById(R.id.layoutGameDetails)
        val layoutRoles: LinearLayout = view.findViewById(R.id.layoutRoles)
        val tvResult: TextView = view.findViewById(R.id.tvResult)
        val divider: View = view.findViewById(R.id.divider)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_game_card, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val game = games[position]
        val isEnabled = enabledStates[game.key] ?: true

        holder.tvGameIcon.text = game.icon
        holder.tvGameName.text = game.name

        // 게임별 그라데이션 적용
        val gradient = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(game.gradientStart.toInt(), game.gradientEnd.toInt())
        )
        gradient.cornerRadii = floatArrayOf(16f, 16f, 16f, 16f, 0f, 0f, 0f, 0f)
        gradient.alpha = if (isEnabled) 40 else 15
        holder.layoutGameHeader.background = gradient

        // ★ 핵심: 리스너를 먼저 해제한 후 isChecked 설정 → 리스너 재등록
        // 그렇지 않으면 notifyItemChanged → onBindViewHolder → isChecked 설정 →
        // 리스너 재호출 → notifyItemChanged → 무한 루프 크래시
        holder.switchGame.setOnCheckedChangeListener(null)
        holder.switchGame.isChecked = isEnabled
        holder.switchGame.setOnCheckedChangeListener { _, checked ->
            val pos = holder.bindingAdapterPosition
            if (pos == RecyclerView.NO_POSITION) return@setOnCheckedChangeListener
            val g = games[pos]
            enabledStates[g.key] = checked
            onToggle(g.key, checked)
            // 그라데이션 알파만 업데이트 (notifyItemChanged 대신 직접 UI 변경)
            gradient.alpha = if (checked) 40 else 15
            holder.layoutGameHeader.background = gradient
            holder.tvGameStatus.text = if (checked) "활성화" else "비활성화"
        }

        // 결과 표시
        val gameResults = results[game.key]
        if (gameResults != null && gameResults.isNotEmpty()) {
            holder.layoutGameDetails.visibility = View.VISIBLE
            holder.divider.visibility = View.VISIBLE
            holder.layoutRoles.removeAllViews()

            for (result in gameResults) {
                val roleView = TextView(holder.itemView.context).apply {
                    val statusIcon = when (result.status) {
                        CheckinStatus.SUCCESS -> "✅"
                        CheckinStatus.ALREADY_SIGNED -> "☑️"
                        CheckinStatus.NO_ROLE -> "⚠️"
                        CheckinStatus.CAPTCHA -> "🔒"
                        CheckinStatus.MAINTENANCE -> "🔧"
                        CheckinStatus.COOKIE_EXPIRED -> "❌"
                        CheckinStatus.INACTIVE -> "⏸️"
                        CheckinStatus.FAILED -> "❌"
                    }
                    val rolePart = if (result.roleNickname.isNotBlank()) {
                        "${result.roleNickname} (Lv.${result.roleLevel}) "
                    } else ""
                    val rewardPart = if (result.rewardName.isNotBlank()) {
                        "\n  → ${result.rewardName} x${result.rewardCount}"
                    } else ""

                    text = "$statusIcon $rolePart${result.message}$rewardPart"
                    textSize = 13f
                    setTextColor(when (result.status) {
                        CheckinStatus.SUCCESS -> Color.parseColor("#4CAF50")
                        CheckinStatus.ALREADY_SIGNED -> Color.parseColor("#FFAB40")
                        CheckinStatus.FAILED, CheckinStatus.COOKIE_EXPIRED -> Color.parseColor("#EF5350")
                        else -> Color.parseColor("#8B949E")
                    })
                    setPadding(0, 4, 0, 4)
                }
                holder.layoutRoles.addView(roleView)
            }

            // 상태 요약
            val hasSuccess = gameResults.any { it.status == CheckinStatus.SUCCESS }
            val allSigned = gameResults.all { it.status == CheckinStatus.ALREADY_SIGNED }
            holder.tvGameStatus.text = when {
                hasSuccess -> "출석 성공!"
                allSigned -> "이미 출석 완료"
                gameResults.any { it.status == CheckinStatus.NO_ROLE } -> "캐릭터 없음"
                gameResults.any { it.status == CheckinStatus.MAINTENANCE } -> "서버 점검 중"
                else -> gameResults.firstOrNull()?.message ?: ""
            }
            holder.tvGameStatus.setTextColor(when {
                hasSuccess -> Color.parseColor("#4CAF50")
                allSigned -> Color.parseColor("#FFAB40")
                else -> Color.parseColor("#8B949E")
            })
        } else {
            holder.layoutGameDetails.visibility = View.GONE
            holder.tvGameStatus.text = if (isEnabled) "활성화" else "비활성화"
            holder.tvGameStatus.setTextColor(Color.parseColor("#8B949E"))
        }
    }

    override fun getItemCount() = games.size

    fun updateResult(result: CheckinResult) {
        val list = results.getOrPut(result.gameKey) { mutableListOf() }
        list.add(result)
        val idx = games.indexOfFirst { it.key == result.gameKey }
        if (idx >= 0) notifyItemChanged(idx)
    }

    fun clearResults() {
        results.clear()
        notifyDataSetChanged()
    }

    /**
     * 게임 활성화 상태만 업데이트 (어댑터 재생성 없이)
     */
    fun updateEnabledStates(newStates: Map<String, Boolean>) {
        enabledStates.clear()
        enabledStates.putAll(newStates)
        notifyDataSetChanged()
    }
}
