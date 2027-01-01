package app.superbook.notes.backup

import android.content.Context
import android.net.Uri
import app.superbook.notes.SuperbookApp
import app.superbook.notes.domain.AutoBackupFrequency
import app.superbook.notes.domain.AutoBackupSchedule
import app.superbook.notes.domain.ExclusiveDataOps
import java.io.File

object AutoBackupRunner {
    suspend fun run(context: Context, force: Boolean = false): AutoBackupWriteResult {
        val app = context.applicationContext as SuperbookApp
        val settings = app.container.settings.current()
        val frequency = AutoBackupFrequency.fromStored(settings.autoBackupFrequency)
        val secrets = AutoBackupSecretStore(context)
        if (!AutoBackupSchedule.canShowAsOn(settings.autoBackupFolderUri, secrets.hasWrappedSecret(), frequency) && !force) {
            return AutoBackupWriteResult(false, "自动备份未开启")
        }
        if (!force && !AutoBackupSchedule.isDue(frequency, settings.autoBackupLastAt, System.currentTimeMillis())) {
            return AutoBackupWriteResult(true, "尚未到自动备份时间")
        }
        val folder = settings.autoBackupFolderUri
        if (folder.isNullOrBlank()) return AutoBackupWriteResult(false, "还没有选择备份文件夹")
        if (!secrets.hasWrappedSecret()) return AutoBackupWriteResult(false, "还没有设置恢复口令")
        if (!ExclusiveDataOps.tryBeginAutoBackup()) {
            return AutoBackupWriteResult(false, "正在恢复或迁移，稍后再自动备份")
        }
        val passphrase = secrets.unwrap()
            ?: run {
                ExclusiveDataOps.endAutoBackup()
                return AutoBackupWriteResult(false, "无法读取本机备份密钥")
            }
        val tmp = File(app.container.files.backupDir, "auto-backup.sbk")
        return try {
            BackupWork.start(context)
            app.container.backup.createBackup(passphrase, tmp)
            val blob = tmp.readBytes()
            val checked = BackupIntegrity.verify(passphrase, blob)
            if (!checked.ok) {
                AutoBackupWriteResult(false, checked.message.ifBlank { "自动备份校验失败" })
            } else {
                val written = AutoBackupFolder.writeVerified(
                    context = context,
                    treeUri = Uri.parse(folder),
                    blob = blob,
                    password = passphrase,
                )
                if (written.ok) {
                    app.container.settings.recordSuccessfulBackup()
                    app.container.settings.recordAutoBackupSuccess()
                }
                written
            }
        } catch (t: Throwable) {
            AutoBackupWriteResult(false, t.message ?: "自动备份失败")
        } finally {
            passphrase.fill('\u0000')
            tmp.delete()
            BackupWork.stop(context)
            ExclusiveDataOps.endAutoBackup()
        }
    }
}
