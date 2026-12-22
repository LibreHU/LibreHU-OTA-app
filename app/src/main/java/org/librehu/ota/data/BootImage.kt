package org.librehu.ota.data

import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.io.SequenceInputStream

/** What a partition image needs besides its own bytes when it is written straight to the partition (no recovery). */
object BootImage {
    /**
     * Boot option of LibreHU's LineageOS, in the header of its boot image. The 4.9 kernel images are published without it:
     * written as they are, Android starts but the MCU, the battery, FM and the MFi chip are refused by SELinux.
     */
    const val PERMISSIVE = "androidboot.selinux=permissive"

    private const val MAGIC = "ANDROID!"

    // Android boot image v0 / v1: command line of 512 bytes (ending with a zero) at offset 64.
    private const val CMDLINE = 64
    private const val CMDLINE_SIZE = 512
    private const val HEADER = CMDLINE + CMDLINE_SIZE

    // AVB footer: the last 64 bytes, which the boot loader reads at the end of the partition.
    private const val FOOTER = 64
    private const val FOOTER_MAGIC = "AVBf"

    /** First bytes of [image] with [PERMISSIVE] on its command line; null when nothing has to change (or can). */
    fun permissiveHeader(image: File): ByteArray? {
        if (image.length() < HEADER) return null
        val header = ByteArray(HEADER)
        RandomAccessFile(image, "r").use { it.readFully(header) }
        if (String(header, 0, MAGIC.length, Charsets.ISO_8859_1) != MAGIC) return null
        val cmdline = String(header, CMDLINE, CMDLINE_SIZE, Charsets.ISO_8859_1).substringBefore('\u0000')
        if (PERMISSIVE in cmdline.split(' ')) return null
        val new = "$cmdline $PERMISSIVE".trim().toByteArray(Charsets.ISO_8859_1)
        require(new.size < CMDLINE_SIZE) { "boot command line too long" }
        header.fill(0, CMDLINE, HEADER)
        new.copyInto(header, CMDLINE)
        return header
    }

    /** [image] with its first bytes replaced by [header]; the file is not changed. */
    fun withHeader(
        image: File,
        header: ByteArray,
    ): InputStream {
        val rest = image.inputStream()
        rest.channel.position(header.size.toLong())
        return SequenceInputStream(ByteArrayInputStream(header), rest)
    }

    fun hasFooter(image: File): Boolean {
        if (image.length() < FOOTER || image.length() % FOOTER != 0L) return false
        val magic = ByteArray(FOOTER_MAGIC.length)
        RandomAccessFile(image, "r").use {
            it.seek(image.length() - FOOTER)
            it.readFully(magic)
        }
        return String(magic, Charsets.ISO_8859_1) == FOOTER_MAGIC
    }

    /**
     * Root script that writes its input ([size] bytes, [sha256]) to the first of [candidates] (paths, wildcards allowed)
     * after a copy in [backup], then reads it back. [footer]: the image ends with an AVB footer; a larger partition (boot
     * grown to 32 MiB, image of 10 MiB) gets a copy of it at its end, else the boot loader would read the one of the
     * previous image. Exit: 3 no partition, 4 too big, 5 backup, 6 and 7 read back different.
     */
    fun writeScript(
        candidates: String,
        size: Long,
        sha256: String,
        backup: String,
        footer: Boolean,
    ): String =
        """
        part=""
        for p in $candidates; do
          [ -e "${'$'}p" ] && { part=${'$'}p; break; }
        done
        [ -n "${'$'}part" ] || { echo "NOPART"; exit 3; }
        psize=${'$'}(blockdev --getsize64 "${'$'}part")
        [ $size -le "${'$'}psize" ] || { echo "TOOBIG ${'$'}psize"; exit 4; }
        blockdev --setrw "${'$'}part" 2>/dev/null
        mkdir -p "${'$'}(dirname "$backup")" && dd if="${'$'}part" of="$backup" bs=1048576 2>/dev/null || { echo "BACKUP"; exit 5; }
        cat > "${'$'}part" && sync
        w=${'$'}(head -c $size "${'$'}part" | sha256sum | cut -d' ' -f1)
        [ "${'$'}w" = "$sha256" ] || { echo "VERIFY"; exit 6; }
        foot() { dd if="${'$'}part" bs=$FOOTER skip=${'$'}(( ${'$'}1 / $FOOTER - 1 )) count=1 2>/dev/null; }
        if [ ${if (footer) 1 else 0} = 1 ] && [ "${'$'}psize" -gt $size ]; then
          foot $size | dd of="${'$'}part" bs=$FOOTER seek=${'$'}(( psize / $FOOTER - 1 )) conv=notrunc 2>/dev/null
          sync
          [ "${'$'}(foot $size | sha256sum)" = "${'$'}(foot ${'$'}psize | sha256sum)" ] || { echo "VERIFY footer"; exit 7; }
        fi
        echo "OK ${'$'}part"
        """.trimIndent()
}
