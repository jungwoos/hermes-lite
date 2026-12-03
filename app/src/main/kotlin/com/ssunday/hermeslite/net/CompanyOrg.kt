package com.ssunday.hermeslite.net

/** Pure geometry for the Team org chart (units are dp). Drawing lives in the UI; this only decides where things go and what connects. */
enum class OrgKind { OWNER, HEAD, COORDINATOR, BAND, WORKER }

data class OrgNode(val id: String, val kind: OrgKind, val label: String, val x: Float, val y: Float, val w: Float, val h: Float) {
    val cx get() = x + w / 2
    val cy get() = y + h / 2
}

/** [edges] is the reporting tree (parent id, child id); [runLinks] goes from a busy worker to the coordinator of the project it works on. */
data class OrgLayout(val nodes: List<OrgNode>, val edges: List<Pair<String, String>>, val runLinks: List<Pair<String, String>>, val height: Float)

const val ORG_NODE_H = 40f
private const val GAP = 8f
private const val ROW_GAP = 28f
private const val BAND_PAD = 8f
private const val BAND_LABEL_H = 20f

fun coordinatorId(slug: String) = "co:$slug"
fun workerId(name: String) = "worker:$name"

/** Lays [ids] out in centred rows inside [width], wrapping when a row can't hold them at [minW]. Returns (id, x, y, w) and the y after the last row. */
private fun flow(count: Int, width: Float, minW: Float, maxW: Float, top: Float): Pair<List<Triple<Float, Float, Float>>, Float> {
    if (count == 0) return emptyList<Triple<Float, Float, Float>>() to top
    val perRow = maxOf(1, ((width + GAP) / (minW + GAP)).toInt())
    val out = ArrayList<Triple<Float, Float, Float>>()
    var y = top
    var i = 0
    while (i < count) {
        val k = minOf(perRow, count - i)
        val w = ((width - GAP * (k - 1)) / k).coerceAtMost(maxW)
        val x0 = (width - (w * k + GAP * (k - 1))) / 2
        repeat(k) { out += Triple(x0 + it * (w + GAP), y, w) }
        i += k
        y += ORG_NODE_H + GAP
    }
    return out to (y - GAP)
}

fun orgLayout(o: CompanyOverview, width: Float, bandLabel: String): OrgLayout {
    val nodes = ArrayList<OrgNode>()
    val edges = ArrayList<Pair<String, String>>()
    val topW = minOf(width, 160f)
    var y = 0f
    nodes += OrgNode("owner", OrgKind.OWNER, o.ownerLabel.orEmpty(), (width - topW) / 2, y, topW, ORG_NODE_H)
    y += ORG_NODE_H + ROW_GAP
    nodes += OrgNode("head", OrgKind.HEAD, o.headName.orEmpty(), (width - topW) / 2, y, topW, ORG_NODE_H)
    edges += "owner" to "head"
    y += ORG_NODE_H + ROW_GAP

    val cos = o.projects.filter { it.coordinator != null }
    val (coPos, afterCo) = flow(cos.size, width, 88f, 150f, y)
    cos.forEachIndexed { i, p ->
        val (x, cy, w) = coPos[i]
        nodes += OrgNode(coordinatorId(p.slug), OrgKind.COORDINATOR, p.coordinator.orEmpty(), x, cy, w, ORG_NODE_H)
        edges += "head" to coordinatorId(p.slug)
    }
    y = afterCo + ROW_GAP

    val inner = width - 2 * BAND_PAD
    val (wPos, afterW) = flow(o.workers.size, inner, 72f, 120f, y + BAND_LABEL_H)
    val bandBottom = (if (o.workers.isEmpty()) y + BAND_LABEL_H else afterW) + BAND_PAD
    nodes += OrgNode("band", OrgKind.BAND, bandLabel, 0f, y - BAND_PAD / 2, width, bandBottom - y + BAND_PAD / 2)
    o.workers.forEachIndexed { i, w ->
        val (x, wy, ww) = wPos[i]
        nodes += OrgNode(workerId(w.name), OrgKind.WORKER, w.name, x + BAND_PAD, wy, ww, ORG_NODE_H)
    }

    val coSlugs = cos.map { it.slug }.toSet()
    val links = o.workers.flatMap { w ->
        w.running.mapNotNull { it.project }.filter { it in coSlugs }.distinct().map { workerId(w.name) to coordinatorId(it) }
    }
    return OrgLayout(nodes, edges, links, bandBottom)
}

/** One spoken line per coordinator for TalkBack, e.g. "Demo: demo-co, builder working, 2 approvals". */
fun coordinatorSpeech(r: CoordinatorRow, approvals: String): String =
    r.project + ": " + r.coordinator +
        (if (r.workers.isNotEmpty()) ", " + r.workers.joinToString() + " working" else "") +
        (if (r.waiting > 0) ", $approvals" else "")
