package com.kubodrift.app.scanner

import com.kubodrift.app.cube.CubeColor
import com.kubodrift.app.cube.CubeFace
import com.kubodrift.app.cube.CubeState
import com.kubodrift.app.data.ScanColorProfile
import com.kubodrift.app.data.ScanTolerance
import com.kubodrift.app.megaminx.MegaminxColor
import com.kubodrift.app.megaminx.MegaminxFace
import com.kubodrift.app.megaminx.MegaminxState
import com.kubodrift.app.pyraminx.PyraminxColor
import com.kubodrift.app.pyraminx.PyraminxFace
import com.kubodrift.app.pyraminx.PyraminxState
import com.kubodrift.app.skewb.SkewbState

data class ClassificationResult(
    val cubeState: CubeState,
    val lowConfidenceIndices: Set<Int>,
    val averageDeltaE: Double
)

data class PyraminxClassificationResult(
    val state: PyraminxState,
    val lowConfidenceIndices: Set<Int>,
    val averageDeltaE: Double
)

data class SkewbClassificationResult(
    val state: SkewbState,
    val lowConfidenceIndices: Set<Int>,
    val averageDeltaE: Double
)

data class MegaminxClassificationResult(
    val state: MegaminxState,
    val lowConfidenceIndices: Set<Int>,
    val averageDeltaE: Double
)

/**
 * Pure-Kotlin perceptual CIELAB color classifier.
 * - Real-time preview uses quick reference-LAB + chroma/lightness heuristic.
 * - Final 6-face classification calibrates directly off the 6 photographed center stickers
 *   and runs capacity-constrained balanced assignment (9 stickers per color) via
 *   exact minimum-cost flow / shortest augmenting path.
 */
object ColorClassifier {

    private fun adjustedPrototype(base: LabColor, profile: ScanColorProfile): LabColor = when (profile) {
        ScanColorProfile.STANDARD -> base
        ScanColorProfile.VIVID -> LabColor(
            (base.l + 2.0).coerceIn(0.0, 100.0),
            base.a * 1.15,
            base.b * 1.15
        )
        ScanColorProfile.PASTEL -> LabColor(
            (base.l + 5.0).coerceIn(0.0, 100.0),
            base.a * 0.78,
            base.b * 0.78
        )
    }

    private fun confidenceThresholds(tolerance: ScanTolerance): Pair<Double, Double> = when (tolerance) {
        ScanTolerance.STRICT -> 11.0 to 32.0
        ScanTolerance.BALANCED -> 8.0 to 38.0
        ScanTolerance.RELAXED -> 5.0 to 46.0
    }

    /** Fast single-sticker classification for live camera overlay dots. */
    fun classifySingleSticker(
        lab: LabColor,
        profile: ScanColorProfile = ScanColorProfile.STANDARD
    ): CubeColor {
        val whiteChromaMax = if (profile == ScanColorProfile.PASTEL) 13.5 else 18.0
        // Low-chroma high-lightness strongly indicates white (handles warm/cool ambient tint)
        if (lab.chroma < whiteChromaMax && lab.l > 52.0) {
            return CubeColor.U
        }
        return CubeColor.entries.minBy { adjustedPrototype(it.referenceLab, profile).weightedDistance(lab) }
    }

    /**
     * Classifies all 6*size*size scanned stickers.
     * - For odd cubes (3x3 / 5x5): calibrates directly off the 6 photographed fixed centers.
     * - For even cubes (2x2 / 4x4): runs lighting-normalized balanced K-Means (K=6, capacity=size*size)
     *   via exact minimum-cost flow so warm/cool tints never break even-cube recognition.
     */
    fun classifyAllSixFaces(
        scannedFaces: Map<CubeFace, List<LabColor>>,
        size: Int = 3,
        profile: ScanColorProfile = ScanColorProfile.STANDARD,
        tolerance: ScanTolerance = ScanTolerance.BALANCED
    ): ClassificationResult {
        require(scannedFaces.size == 6) { "All 6 faces must be scanned" }
        require(size in 2..7) { "Unsupported cube size: $size" }
        if (!CubeFace.hasFixedCenter(size)) {
            return classifyEvenCube(scannedFaces, size, profile, tolerance)
        }
        val (minMargin, maxCost) = confidenceThresholds(tolerance)

        val colors = CubeColor.entries // U, R, F, D, L, B (6 colors)
        val faces = CubeFace.entries   // U, R, F, D, L, B (6 faces)
        val faceSize = size * size
        val centerLocal = CubeFace.centerLocalIndex(size)
        val nonCenterPerFace = faceSize - 1
        val totalNonCenter = 6 * nonCenterPerFace

        // 1. Prototypes come directly from the 6 photographed fixed centers.
        val prototypes = Array(6) { idx ->
            val face = faces[idx]
            val list = scannedFaces[face] ?: error("Missing face $face")
            require(list.size == faceSize) { "Face $face must have $faceSize LAB samples" }
            list[centerLocal]
        }

        // 2. Collect all non-center stickers and build the cost matrix.
        val nonCenterIndices = ArrayList<Int>(totalNonCenter)
        val nonCenterLabs = ArrayList<LabColor>(totalNonCenter)
        for (face in faces) {
            val samples = scannedFaces[face]!!
            val off = face.offset(size)
            for (local in 0 until faceSize) {
                if (local == centerLocal) continue
                nonCenterIndices.add(off + local)
                nonCenterLabs.add(samples[local])
            }
        }

        // Cost[i][c] = weighted LAB distance from sticker i to color prototype c.
        val cost = Array(totalNonCenter) { i ->
            DoubleArray(6) { c ->
                nonCenterLabs[i].weightedDistance(prototypes[c])
            }
        }

        // 3. Exact min-cost balanced assignment: equal capacity per color
        //    (plus 1 fixed center each = exactly faceSize per color).
        val assignment = solveBalancedAssignment(
            cost = cost,
            stickers = totalNonCenter,
            classes = 6,
            capacity = nonCenterPerFace
        )

        val facelets = Array(6 * faceSize) { CubeColor.U }
        for (faceIdx in 0 until 6) {
            facelets[faces[faceIdx].centerIndex(size)] = colors[faceIdx]
        }

        val lowConfidence = HashSet<Int>()
        var totalDeltaE = 0.0

        for (i in 0 until totalNonCenter) {
            val stickerIdx = nonCenterIndices[i]
            val chosenClass = assignment[i]
            facelets[stickerIdx] = colors[chosenClass]

            val chosenCost = cost[i][chosenClass]
            totalDeltaE += nonCenterLabs[i].deltaE(prototypes[chosenClass])

            var bestOtherCost = Double.MAX_VALUE
            for (c in 0 until 6) {
                if (c != chosenClass && cost[i][c] < bestOtherCost) {
                    bestOtherCost = cost[i][c]
                }
            }
            val margin = bestOtherCost - chosenCost
            if (margin < minMargin || chosenCost > maxCost) {
                lowConfidence.add(stickerIdx)
            }
        }

        return ClassificationResult(
            cubeState = CubeState(facelets.toList(), size = size),
            lowConfidenceIndices = lowConfidence,
            averageDeltaE = totalDeltaE / totalNonCenter.toDouble()
        )
    }

    private fun classifyEvenCube(
        scannedFaces: Map<CubeFace, List<LabColor>>,
        size: Int,
        profile: ScanColorProfile,
        tolerance: ScanTolerance
    ): ClassificationResult {
        val (minMargin, maxCost) = confidenceThresholds(tolerance)
        val colors = CubeColor.entries
        val faces = CubeFace.entries
        val faceSize = size * size
        val totalStickers = 6 * faceSize

        val allLabs = ArrayList<LabColor>(totalStickers)
        val allIndices = ArrayList<Int>(totalStickers)
        for (face in faces) {
            val samples = scannedFaces[face] ?: error("Missing face $face")
            require(samples.size == faceSize) { "Face $face must have $faceSize LAB samples" }
            val off = face.offset(size)
            for (local in 0 until faceSize) {
                allIndices.add(off + local)
                allLabs.add(samples[local])
            }
        }

        // Seed balanced K-Means prototypes using reference CIELAB balanced assignment
        val prototypes = Array(6) { adjustedPrototype(colors[it].referenceLab, profile) }
        var cost = Array(totalStickers) { i ->
            DoubleArray(6) { c -> allLabs[i].weightedDistance(prototypes[c]) }
        }
        var assignment = solveBalancedAssignment(cost, totalStickers, 6, faceSize)

        // Refine prototypes iteratively with per-class median LAB (glare/lighting robust)
        repeat(6) {
            var changed = false
            for (c in 0 until 6) {
                val cluster = ArrayList<LabColor>(faceSize)
                for (i in 0 until totalStickers) {
                    if (assignment[i] == c) cluster.add(allLabs[i])
                }
                if (cluster.isNotEmpty()) {
                    prototypes[c] = LabColor.median(cluster)
                }
            }
            val nextCost = Array(totalStickers) { i ->
                DoubleArray(6) { c -> allLabs[i].weightedDistance(prototypes[c]) }
            }
            val nextAssign = solveBalancedAssignment(nextCost, totalStickers, 6, faceSize)
            for (i in 0 until totalStickers) {
                if (nextAssign[i] != assignment[i]) {
                    changed = true
                    break
                }
            }
            cost = nextCost
            assignment = nextAssign
            if (!changed) return@repeat
        }

        val facelets = Array(totalStickers) { CubeColor.U }
        val lowConfidence = HashSet<Int>()
        var totalDeltaE = 0.0

        for (i in 0 until totalStickers) {
            val stickerIdx = allIndices[i]
            val chosenClass = assignment[i]
            facelets[stickerIdx] = colors[chosenClass]

            val chosenCost = cost[i][chosenClass]
            totalDeltaE += allLabs[i].deltaE(prototypes[chosenClass])

            var bestOtherCost = Double.MAX_VALUE
            for (c in 0 until 6) {
                if (c != chosenClass && cost[i][c] < bestOtherCost) {
                    bestOtherCost = cost[i][c]
                }
            }
            if (bestOtherCost - chosenCost < minMargin || chosenCost > maxCost) {
                lowConfidence.add(stickerIdx)
            }
        }

        return ClassificationResult(
            cubeState = CubeState(facelets.toList(), size = size),
            lowConfidenceIndices = lowConfidence,
            averageDeltaE = totalDeltaE / totalStickers.toDouble()
        )
    }

    /** Fast single-sticker classification for live Pyraminx viewfinder dots. */
    fun classifySinglePyraminxSticker(
        lab: LabColor,
        profile: ScanColorProfile = ScanColorProfile.STANDARD
    ): PyraminxColor =
        PyraminxColor.entries.minBy { adjustedPrototype(it.referenceLab, profile).weightedDistance(lab) }

    /**
     * Classifies all 36 scanned Pyraminx stickers into exact 9 per color (G, R, B, Y)
     * using median-refined balanced minimum-cost flow.
     */
    fun classifyPyraminx(
        scannedFaces: Map<PyraminxFace, List<LabColor>>,
        profile: ScanColorProfile = ScanColorProfile.STANDARD,
        tolerance: ScanTolerance = ScanTolerance.BALANCED
    ): PyraminxClassificationResult {
        require(scannedFaces.size == 4) { "All 4 Pyraminx faces must be scanned" }
        val (minMargin, maxCost) = confidenceThresholds(tolerance)
        val colors = PyraminxColor.entries
        val faces = PyraminxFace.entries
        val total = 36

        val allLabs = ArrayList<LabColor>(total)
        val allIndices = ArrayList<Int>(total)
        for (face in faces) {
            val samples = scannedFaces[face] ?: error("Missing Pyraminx face $face")
            require(samples.size == 9) { "Pyraminx face $face must have 9 LAB samples" }
            for (local in 0 until 9) {
                allLabs.add(samples[local])
                allIndices.add(face.offset + local)
            }
        }

        val prototypes = Array(4) { adjustedPrototype(colors[it].referenceLab, profile) }
        var cost = Array(total) { i ->
            DoubleArray(4) { c -> allLabs[i].weightedDistance(prototypes[c]) }
        }
        var assignment = solveBalancedAssignment(cost, total, 4, 9)

        repeat(5) {
            var changed = false
            for (c in 0 until 4) {
                val cluster = ArrayList<LabColor>(9)
                for (i in 0 until total) {
                    if (assignment[i] == c) cluster.add(allLabs[i])
                }
                if (cluster.isNotEmpty()) prototypes[c] = LabColor.median(cluster)
            }
            val nextCost = Array(total) { i ->
                DoubleArray(4) { c -> allLabs[i].weightedDistance(prototypes[c]) }
            }
            val nextAssign = solveBalancedAssignment(nextCost, total, 4, 9)
            for (i in 0 until total) {
                if (nextAssign[i] != assignment[i]) changed = true
            }
            cost = nextCost
            assignment = nextAssign
            if (!changed) return@repeat
        }

        val facelets = Array(total) { PyraminxColor.GREEN }
        val lowConf = HashSet<Int>()
        var totalDeltaE = 0.0
        for (i in 0 until total) {
            val chosen = assignment[i]
            val idx = allIndices[i]
            facelets[idx] = colors[chosen]
            val chosenCost = cost[i][chosen]
            totalDeltaE += allLabs[i].deltaE(prototypes[chosen])
            var bestOther = Double.MAX_VALUE
            for (c in 0 until 4) {
                if (c != chosen && cost[i][c] < bestOther) bestOther = cost[i][c]
            }
            if (bestOther - chosenCost < minMargin || chosenCost > maxCost) {
                lowConf.add(idx)
            }
        }
        return PyraminxClassificationResult(
            state = PyraminxState(facelets.toList()),
            lowConfidenceIndices = lowConf,
            averageDeltaE = totalDeltaE / total.toDouble()
        )
    }

    /**
     * Classifies all 30 scanned Skewb stickers into exact 5 per color (6 standard colors).
     */
    fun classifySkewb(
        scannedFaces: Map<CubeFace, List<LabColor>>,
        profile: ScanColorProfile = ScanColorProfile.STANDARD,
        tolerance: ScanTolerance = ScanTolerance.BALANCED
    ): SkewbClassificationResult {
        require(scannedFaces.size == 6) { "All 6 Skewb faces must be scanned" }
        val (minMargin, maxCost) = confidenceThresholds(tolerance)
        val colors = CubeColor.entries
        val faces = CubeFace.entries
        val total = 30

        val allLabs = ArrayList<LabColor>(total)
        val allIndices = ArrayList<Int>(total)
        for (face in faces) {
            val samples = scannedFaces[face] ?: error("Missing Skewb face $face")
            require(samples.size == 5) { "Skewb face $face must have 5 LAB samples" }
            val off = SkewbState.faceOffset(face)
            for (local in 0 until 5) {
                allLabs.add(samples[local])
                allIndices.add(off + local)
            }
        }

        val prototypes = Array(6) { adjustedPrototype(colors[it].referenceLab, profile) }
        var cost = Array(total) { i ->
            DoubleArray(6) { c -> allLabs[i].weightedDistance(prototypes[c]) }
        }
        var assignment = solveBalancedAssignment(cost, total, 6, 5)

        repeat(5) {
            var changed = false
            for (c in 0 until 6) {
                val cluster = ArrayList<LabColor>(5)
                for (i in 0 until total) {
                    if (assignment[i] == c) cluster.add(allLabs[i])
                }
                if (cluster.isNotEmpty()) prototypes[c] = LabColor.median(cluster)
            }
            val nextCost = Array(total) { i ->
                DoubleArray(6) { c -> allLabs[i].weightedDistance(prototypes[c]) }
            }
            val nextAssign = solveBalancedAssignment(nextCost, total, 6, 5)
            for (i in 0 until total) if (nextAssign[i] != assignment[i]) changed = true
            cost = nextCost
            assignment = nextAssign
            if (!changed) return@repeat
        }

        val facelets = Array(total) { CubeColor.U }
        val lowConf = HashSet<Int>()
        var totalDeltaE = 0.0
        for (i in 0 until total) {
            val chosen = assignment[i]
            val idx = allIndices[i]
            facelets[idx] = colors[chosen]
            val chosenCost = cost[i][chosen]
            totalDeltaE += allLabs[i].deltaE(prototypes[chosen])
            var bestOther = Double.MAX_VALUE
            for (c in 0 until 6) if (c != chosen && cost[i][c] < bestOther) bestOther = cost[i][c]
            if (bestOther - chosenCost < minMargin || chosenCost > maxCost) lowConf.add(idx)
        }
        return SkewbClassificationResult(
            state = SkewbState(facelets.toList()),
            lowConfidenceIndices = lowConf,
            averageDeltaE = totalDeltaE / total.toDouble()
        )
    }

    /** Real-time nearest-color preview for 11 Megaminx face samples against the 12 color prototypes. */
    fun previewMegaminxFace(
        samples: List<LabColor>,
        livePrototypes: Map<MegaminxColor, LabColor> = emptyMap(),
        profile: ScanColorProfile = ScanColorProfile.STANDARD
    ): List<MegaminxColor> {
        val colors = MegaminxColor.entries
        val protos = colors.associateWith { c ->
            livePrototypes[c] ?: adjustedPrototype(c.referenceLab, profile)
        }
        return samples.map { lab ->
            colors.minBy { c -> lab.weightedDistance(protos.getValue(c)) }
        }
    }

    /**
     * Exact balanced 12-color Megaminx classification:
     * Locks all 12 center stickers to their canonical face colors, blends each face's center
     * sample (75%) with its reference LAB (25%) for lighting adaptation, and assigns the
     * 120 outer stickers (10 per color) via exact minimum-cost flow.
     */
    fun classifyMegaminx(
        scannedFaces: Map<MegaminxFace, List<LabColor>>,
        profile: ScanColorProfile = ScanColorProfile.STANDARD,
        tolerance: ScanTolerance = ScanTolerance.BALANCED
    ): MegaminxClassificationResult {
        require(scannedFaces.size == 12) { "All 12 Megaminx faces must be scanned" }
        val (minMargin, maxCost) = confidenceThresholds(tolerance)
        val colors = MegaminxColor.entries
        val faces = MegaminxFace.entries

        val prototypes = Array(12) { cIdx ->
            val face = faces[cIdx]
            val ref = adjustedPrototype(face.defaultColor.referenceLab, profile)
            val centerSample = scannedFaces[face]?.getOrNull(0)
            if (centerSample != null) {
                LabColor(
                    l = 0.75 * centerSample.l + 0.25 * ref.l,
                    a = 0.75 * centerSample.a + 0.25 * ref.a,
                    b = 0.75 * centerSample.b + 0.25 * ref.b
                )
            } else {
                ref
            }
        }

        val outerLabs = ArrayList<LabColor>(120)
        val outerIndices = ArrayList<Int>(120)
        val facelets = Array(132) { idx -> faces[idx / 11].defaultColor }

        for (face in faces) {
            val samples = scannedFaces[face] ?: error("Missing Megaminx face $face")
            require(samples.size == 11) { "Megaminx face $face must have 11 LAB samples" }
            val off = MegaminxState.faceOffset(face)
            facelets[off] = face.defaultColor
            for (local in 1 until 11) {
                outerLabs.add(samples[local])
                outerIndices.add(off + local)
            }
        }

        val cost = Array(120) { i ->
            DoubleArray(12) { c -> outerLabs[i].weightedDistance(prototypes[c]) }
        }
        val assignment = solveBalancedAssignment(cost, 120, 12, 10)
        val lowConf = HashSet<Int>()
        var totalDeltaE = 0.0
        for (i in 0 until 120) {
            val chosen = assignment[i]
            val idx = outerIndices[i]
            facelets[idx] = colors[chosen]
            val chosenCost = cost[i][chosen]
            totalDeltaE += outerLabs[i].deltaE(prototypes[chosen])
            var bestOther = Double.MAX_VALUE
            for (c in 0 until 12) if (c != chosen && cost[i][c] < bestOther) bestOther = cost[i][c]
            if (bestOther - chosenCost < minMargin || chosenCost > maxCost) lowConf.add(idx)
        }
        return MegaminxClassificationResult(
            state = MegaminxState(facelets.toList()),
            lowConfidenceIndices = lowConf,
            averageDeltaE = totalDeltaE / 120.0
        )
    }

    /**
     * Exact minimum-cost flow using Bellman-Ford/SPFA on a tiny 56-node graph.
     * Source (0) -> 48 stickers (1..48, cap 1, cost 0) -> 6 colors (49..54, cap 1, cost[i][c]) -> Sink (55, cap 8).
     * Runs in < 1ms on mobile hardware and guarantees global optimality.
     */
    private fun solveBalancedAssignment(
        cost: Array<DoubleArray>,
        stickers: Int,
        classes: Int,
        capacity: Int
    ): IntArray {
        val source = 0
        val stickerBase = 1
        val classBase = stickerBase + stickers
        val sink = classBase + classes
        val n = sink + 1

        data class Edge(val to: Int, val rev: Int, var cap: Int, val cost: Double)

        val graph = Array(n) { ArrayList<Edge>() }
        fun addEdge(u: Int, v: Int, cap: Int, c: Double) {
            val fwd = Edge(v, graph[v].size, cap, c)
            val bwd = Edge(u, graph[u].size, 0, -c)
            graph[u].add(fwd)
            graph[v].add(bwd)
        }

        for (i in 0 until stickers) {
            addEdge(source, stickerBase + i, 1, 0.0)
            for (c in 0 until classes) {
                addEdge(stickerBase + i, classBase + c, 1, cost[i][c])
            }
        }
        for (c in 0 until classes) {
            addEdge(classBase + c, sink, capacity, 0.0)
        }

        val inf = 1e18
        val dist = DoubleArray(n)
        val inQueue = BooleanArray(n)
        val prevNode = IntArray(n)
        val prevEdge = IntArray(n)

        var flow = 0
        while (flow < stickers) {
            dist.fill(inf)
            inQueue.fill(false)
            dist[source] = 0.0
            val queue = ArrayDeque<Int>()
            queue.add(source)
            inQueue[source] = true

            while (queue.isNotEmpty()) {
                val u = queue.removeFirst()
                inQueue[u] = false
                for (ei in graph[u].indices) {
                    val e = graph[u][ei]
                    if (e.cap > 0 && dist[u] + e.cost + 1e-9 < dist[e.to]) {
                        dist[e.to] = dist[u] + e.cost
                        prevNode[e.to] = u
                        prevEdge[e.to] = ei
                        if (!inQueue[e.to]) {
                            queue.add(e.to)
                            inQueue[e.to] = true
                        }
                    }
                }
            }

            if (dist[sink] >= inf / 2) break

            var v = sink
            while (v != source) {
                val u = prevNode[v]
                val ei = prevEdge[v]
                val e = graph[u][ei]
                e.cap -= 1
                graph[v][e.rev].cap += 1
                v = u
            }
            flow++
        }

        val result = IntArray(stickers)
        for (i in 0 until stickers) {
            val u = stickerBase + i
            for (e in graph[u]) {
                if (e.to in classBase until sink && e.cap == 0) {
                    result[i] = e.to - classBase
                    break
                }
            }
        }
        return result
    }
}
