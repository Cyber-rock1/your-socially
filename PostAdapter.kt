package com.dibabiswas.yoursocially

import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton

class PostAdapter(
    private val items: MutableList<Post>,
    private val onLike: (Post) -> Unit,
    private val onShare: (Post) -> Unit
) : RecyclerView.Adapter<PostAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val author: TextView = v.findViewById(R.id.tvPostAuthor)
        val time: TextView = v.findViewById(R.id.tvPostTime)
        val body: TextView = v.findViewById(R.id.tvPostBody)
        val likeBtn: MaterialButton = v.findViewById(R.id.btnLikePost)
        val shareBtn: MaterialButton = v.findViewById(R.id.btnSharePost)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_post, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val p = items[position]
        holder.author.text = p.author
        holder.body.text = p.text
        holder.time.text = if (p.createdAt > 0L) {
            DateUtils.getRelativeTimeSpanString(p.createdAt)
        } else {
            "Just now"
        }
        holder.likeBtn.text = if (p.likes > 0) "Like (${p.likes})" else "Like"
        holder.likeBtn.setOnClickListener { onLike(p) }
        holder.shareBtn.setOnClickListener { onShare(p) }
    }

    override fun getItemCount(): Int = items.size

    fun replaceAll(newItems: List<Post>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }
}
