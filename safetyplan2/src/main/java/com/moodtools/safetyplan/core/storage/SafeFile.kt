package com.moodtools.safetyplan.core.storage

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * The file operations the plan depends on, as an interface so tests can make them fail (a full disk).
 * A write either replaces the whole file or changes nothing.
 */
interface FileSystem {
    /** Null when there is no such file. Throws when it is there and can't be read. */
    @Throws(IOException::class)
    fun read(file: File): ByteArray?

    /** Writes beside [file], flushes to the disk, then renames over it. The old contents stay until the rename. */
    @Throws(IOException::class)
    fun writeAtomically(file: File, bytes: ByteArray)

    /** Renames [from] to [to], replacing nothing: [to] must not exist. */
    @Throws(IOException::class)
    fun move(from: File, to: File)

    companion object {
        val real: FileSystem = RealFileSystem
    }
}

private object RealFileSystem : FileSystem {
    override fun read(file: File): ByteArray? = if (!file.exists()) null else file.readBytes()

    override fun writeAtomically(file: File, bytes: ByteArray) {
        val folder = file.absoluteFile.parentFile ?: throw IOException("No folder for ${file.name}")
        Files.createDirectories(folder.toPath())
        val temporary = File(folder, "${file.name}.tmp")
        try {
            FileOutputStream(temporary).use { stream ->
                stream.write(bytes)
                stream.flush()
                stream.fd.sync()
            }
            Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (e: IOException) {
            temporary.delete()
            throw e
        }
    }

    override fun move(from: File, to: File) {
        val folder = to.absoluteFile.parentFile ?: throw IOException("No folder for ${to.name}")
        Files.createDirectories(folder.toPath())
        Files.move(from.toPath(), to.toPath())
    }
}
