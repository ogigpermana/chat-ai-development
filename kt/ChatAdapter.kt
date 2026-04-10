package com.igoy86.ollamachat.ui.adapter

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.view.*
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.igoy86.ollamachat.R
import com.igoy86.ollamachat.domain.model.Message
import io.noties.markwon.Markwon

class ChatAdapter(context: Context) : ListAdapter<Message, RecyclerView.ViewHolder>(DiffCallback()) {

    private val markwon = Markwon.create(context)

    companion object {
        private const val VIEW_TYPE_USER = 1
        private const val VIEW_TYPE_AI = 2
    }

    override fun getItemViewType(position: Int): Int {
        return if (getItem(position).isUser) VIEW_TYPE_USER else VIEW_TYPE_AI
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == VIEW_TYPE_USER) {
            val view = inflater.inflate(R.layout.item_message_user, parent, false)
            UserViewHolder(view)
        } else {
            val view = inflater.inflate(R.layout.item_message_ai, parent, false)
            AiViewHolder(view)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val message = getItem(position)
        when (holder) {
            is UserViewHolder -> holder.bind(message)
            is AiViewHolder -> holder.bind(message, markwon)
        }
    }

    class UserViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val tvMessage: TextView = view.findViewById(R.id.tvMessage)

        fun bind(message: Message) {
            tvMessage.text = message.content
        }
    }

    class AiViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val tvMessage: TextView = itemView.findViewById(R.id.tvMessage)
        private val actionBar: LinearLayout = itemView.findViewById(R.id.actionBar)
        private val btnCopy: ImageButton = itemView.findViewById(R.id.btnCopy)
        private val btnShare: ImageButton = itemView.findViewById(R.id.btnShare)
        private var dotAnim: Animation? = null

        fun bind(message: Message, markwon: Markwon) {
            if (message.content.isEmpty()) {
                tvMessage.text = "..."
                actionBar.visibility = View.GONE
                startDotAnimation()
            } else {
                stopDotAnimation()
                markwon.setMarkdown(tvMessage, message.content)
                tvMessage.movementMethod = null
                actionBar.visibility = View.VISIBLE

                btnCopy.setOnClickListener {
                    val clipboard = itemView.context
                        .getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val clip = ClipData.newPlainText("AI Response", message.content)
                    clipboard.setPrimaryClip(clip)
                    Toast.makeText(itemView.context, "Copied!", Toast.LENGTH_SHORT).show()
                }

                btnShare.setOnClickListener {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, message.content)
                    }
                    itemView.context.startActivity(
                        Intent.createChooser(intent, "Share via")
                    )
                }
            }
        }

        private fun startDotAnimation() {
            if (dotAnim != null) return
            dotAnim = AlphaAnimation(0.2f, 1.0f).apply {
                duration = 500
                repeatMode = Animation.REVERSE
                repeatCount = Animation.INFINITE
            }
            tvMessage.startAnimation(dotAnim)
        }

        private fun stopDotAnimation() {
            tvMessage.clearAnimation()
            dotAnim = null
        }
    }

    class DiffCallback : DiffUtil.ItemCallback<Message>() {
        override fun areItemsTheSame(oldItem: Message, newItem: Message) =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: Message, newItem: Message) =
            oldItem == newItem
    }
}
