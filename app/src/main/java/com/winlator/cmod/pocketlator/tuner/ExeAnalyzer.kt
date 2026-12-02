package com.winlator.cmod.pocketlator.tuner

import android.os.Environment
import com.winlator.cmod.container.Shortcut
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale

/**
 * Auto-tuner stage A: static analysis of a Windows game without starting it.
 * Reads PE headers (architecture, imported DLLs incl. delay-loaded) of the game exe and of
 * engine DLLs next to it, and recognises common engines from typical files.
 */
object ExeAnalyzer {

    data class PeInfo(val is64Bit: Boolean, val imports: Set<String>, val dotNet: Boolean)

    data class Analysis(
        val exe: File?,
        val is64Bit: Boolean?,
        val dx: String,              // d3d8, d3d9, d3d10, d3d11, d3d12, ddraw, opengl, vulkan, unknown
        val dxAll: Set<String>,
        val engine: String,          // unity, unreal4, unreal3, gamemaker, rpgmaker, renpy, godot, source, xna, dotnet, electron, unknown
        val dotNet: Boolean,
        val imports: Set<String>
    ) {
        val arch: String get() = when (is64Bit) { true -> "x64"; false -> "x86"; null -> "unknown" }
        fun facts(): Map<String, String> = mapOf("dx" to dx, "engine" to engine, "arch" to arch, "dotnet" to dotNet.toString())
    }

    fun resolveExe(shortcut: Shortcut): File? {
        val path = shortcut.path?.replace('\\', '/')?.trim()?.trim('"') ?: return null
        if (path.startsWith("/")) return File(path).takeIf { it.isFile }
        if (path.length < 3 || path[1] != ':' || path[2] != '/') return null
        val drive = path.substring(0, 1).lowercase(Locale.ROOT)
        val relative = path.substring(3)
        val container = shortcut.container
        for (entry in container.drivesIterator()) {
            if (entry != null && entry.size >= 2 && entry[0]?.replace(":", "")?.trim()?.equals(drive, true) == true) {
                File(entry[1], relative).takeIf { it.isFile }?.let { return it }
            }
        }
        if (drive == "c") File(container.getRootDir(), ".wine/drive_c/$relative").takeIf { it.isFile }?.let { return it }
        val roots = when (drive) {
            "d" -> listOf(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), Environment.getExternalStorageDirectory())
            "z" -> listOf(File("/"))
            else -> emptyList()
        }
        return roots.map { File(it, relative) }.firstOrNull { it.isFile }
    }

    fun analyze(shortcut: Shortcut): Analysis {
        val exe = resolveExe(shortcut) ?: return Analysis(null, null, "unknown", emptySet(), "unknown", false, emptySet())
        return analyze(exe)
    }

    fun analyze(exe: File): Analysis {
        val main = readPe(exe)
        val dir = exe.parentFile
        val imports = HashSet<String>(main?.imports ?: emptySet())
        var dotNet = main?.dotNet == true
        val engine = detectEngine(exe)
        // Engines usually load the renderer from a DLL next to the exe.
        val extra = mutableListOf<File>()
        dir?.listFiles()?.filter {
            it.isFile && it.name.lowercase(Locale.ROOT).endsWith(".dll") && it.length() in 1..80_000_000L
        }?.sortedBy { dllPriority(it.name) }?.take(24)?.let { extra.addAll(it) }
        if (engine == "unreal4") {
            // UE launcher exe -> real binary in <Game>/Binaries/Win64
            dir?.listFiles()?.filter { it.isDirectory }?.forEach { sub ->
                File(sub, "Binaries/Win64").listFiles()?.filter { it.name.lowercase(Locale.ROOT).endsWith(".exe") }?.forEach { extra.add(it) }
            }
        }
        for (f in extra) readPe(f)?.let { pe -> imports.addAll(pe.imports); if (pe.dotNet && f == exe) dotNet = true }
        val dxAll = linkedSetOf<String>()
        fun has(vararg names: String) = names.any { it in imports }
        if (has("d3d12.dll")) dxAll += "d3d12"
        if (has("d3d11.dll")) dxAll += "d3d11"
        if (has("d3d10.dll", "d3d10_1.dll", "d3d10core.dll")) dxAll += "d3d10"
        if (has("d3d9.dll")) dxAll += "d3d9"
        if (has("d3d8.dll")) dxAll += "d3d8"
        if (has("ddraw.dll")) dxAll += "ddraw"
        if (has("opengl32.dll")) dxAll += "opengl"
        if (has("vulkan-1.dll")) dxAll += "vulkan"
        if (dxAll.isEmpty() && has("dxgi.dll")) dxAll += "d3d11"
        // Engine knowledge when imports are dynamic.
        if (dxAll.isEmpty()) when (engine) {
            "unity", "unreal4" -> dxAll += "d3d11"
            "unreal3", "source" -> dxAll += "d3d9"
            "xna" -> dxAll += "d3d9"
            "gamemaker" -> dxAll += "d3d11"
            "rpgmaker", "renpy", "godot", "electron" -> dxAll += "opengl"
        }
        val primary = listOf("d3d12", "d3d11", "d3d10", "d3d9", "d3d8", "ddraw", "vulkan", "opengl").firstOrNull { it in dxAll } ?: "unknown"
        return Analysis(exe, main?.is64Bit, primary, dxAll, engine, dotNet, imports)
    }

    private fun dllPriority(name: String): Int {
        val n = name.lowercase(Locale.ROOT)
        return when {
            n == "unityplayer.dll" -> 0
            n.contains("render") || n.contains("engine") || n.contains("d3d") || n.contains("gfx") -> 1
            else -> 2
        }
    }

    fun detectEngine(exe: File): String {
        val dir = exe.parentFile ?: return "unknown"
        val base = exe.nameWithoutExtension
        val names = dir.list()?.map { it.lowercase(Locale.ROOT) }?.toSet() ?: emptySet()
        fun exists(rel: String) = File(dir, rel).exists()
        return when {
            "unityplayer.dll" in names || exists("${base}_Data") -> "unity"
            exe.name.lowercase(Locale.ROOT).contains("-win64-shipping") || exists("Engine/Binaries") ||
                    File(dir, "../../../Engine").exists() -> "unreal4"
            exists("../../Engine/Config") || exists("../UDKGame") || names.any { it.endsWith(".u") } -> "unreal3"
            "data.win" in names -> "gamemaker"
            names.any { it.startsWith("rgss") && it.endsWith(".dll") } || "game.rgss3a" in names || exists("www/js/rpg_core.js") -> "rpgmaker"
            "renpy" in names || exists("lib/py3-windows-x86_64") -> "renpy"
            exists("$base.pck") -> "godot"
            exists("bin/engine.dll") || "hl2.exe" in names -> "source"
            names.any { it.startsWith("microsoft.xna.framework") } || "fna.dll" in names -> "xna"
            "nw.dll" in names || exists("resources/app.asar") -> "electron"
            else -> "unknown"
        }
    }

    /** Minimal PE parser: machine type and imported DLL names. Never throws. */
    fun readPe(file: File): PeInfo? = try {
        RandomAccessFile(file, "r").use { f -> parse(f) }
    } catch (e: Exception) { null }

    private fun parse(f: RandomAccessFile): PeInfo? {
        if (f.length() < 0x40) return null
        if (u16(f, 0) != 0x5A4D) return null // MZ
        val pe = u32(f, 0x3C)
        if (pe <= 0 || pe > f.length() - 24) return null
        if (u32(f, pe) != 0x00004550L.toInt()) return null // PE\0\0
        val machine = u16(f, pe + 4)
        val sections = u16(f, pe + 6)
        val optSize = u16(f, pe + 20)
        val opt = pe + 24
        val magic = u16(f, opt)
        val is64 = magic == 0x20B || machine == 0x8664 || machine == 0xAA64
        val dataDir = opt + if (magic == 0x20B) 112 else 96
        val importRva = u32(f, dataDir + 8)
        val clrRva = u32(f, dataDir + 14 * 8)
        val delayRva = u32(f, dataDir + 13 * 8)
        val secTable = opt + optSize
        val secs = ArrayList<IntArray>() // va, vsize, rawPtr, rawSize
        for (i in 0 until sections.coerceAtMost(96)) {
            val s = secTable + i * 40
            secs.add(intArrayOf(u32(f, s + 12), u32(f, s + 8), u32(f, s + 20), u32(f, s + 16)))
        }
        fun rvaToOff(rva: Int): Int {
            for (s in secs) {
                val size = maxOf(s[1], s[3])
                if (rva >= s[0] && rva < s[0] + size) return rva - s[0] + s[2]
            }
            return -1
        }
        val imports = linkedSetOf<String>()
        fun readNames(start: Int, entrySize: Int, nameOffset: Int) {
            var off = rvaToOff(start)
            if (off < 0) return
            for (i in 0 until 512) {
                val nameRva = u32(f, off + nameOffset)
                if (nameRva == 0) break
                val nameOff = rvaToOff(nameRva)
                if (nameOff > 0) cstr(f, nameOff)?.let { imports.add(it.lowercase(Locale.ROOT)) }
                off += entrySize
            }
        }
        if (importRva != 0) readNames(importRva, 20, 12)
        if (delayRva != 0) readNames(delayRva, 32, 4)
        return PeInfo(is64, imports, clrRva != 0 || "mscoree.dll" in imports)
    }

    private fun u16(f: RandomAccessFile, off: Int): Int {
        if (off < 0 || off + 2 > f.length()) return 0
        f.seek(off.toLong())
        val b0 = f.read(); val b1 = f.read()
        return (b0 and 0xff) or ((b1 and 0xff) shl 8)
    }

    private fun u32(f: RandomAccessFile, off: Int): Int {
        if (off < 0 || off + 4 > f.length()) return 0
        f.seek(off.toLong())
        val b = ByteArray(4); f.readFully(b)
        return (b[0].toInt() and 0xff) or ((b[1].toInt() and 0xff) shl 8) or
                ((b[2].toInt() and 0xff) shl 16) or ((b[3].toInt() and 0xff) shl 24)
    }

    private fun cstr(f: RandomAccessFile, off: Int): String? {
        if (off < 0 || off >= f.length()) return null
        f.seek(off.toLong())
        val sb = StringBuilder()
        for (i in 0 until 128) {
            val c = f.read()
            if (c <= 0) break
            sb.append(c.toChar())
        }
        return sb.toString().takeIf { it.isNotEmpty() }
    }
}
