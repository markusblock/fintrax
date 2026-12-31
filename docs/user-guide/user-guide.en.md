# Fintrax user guide

Fintrax keeps your personal-finance data on your computer. This guide covers setup, banking data, transaction organization, and data protection.

## 1. Install Fintrax and choose a profile

Download the newest package from [GitHub Releases](https://github.com/markusblock/fintrax/releases/latest). Choose the package for your operating system and processor. Fintrax includes Java 21; you do not need to install Java separately.

All packages are unsigned, and macOS packages are not notarized. Your operating system may warn that the publisher is unknown or the app cannot be verified. Continue only when you obtained the package from the official Fintrax GitHub Releases page and trust its source.

### Windows x64

1. Download `fintrax-VERSION-windows-x64.exe` and run it. The per-user installer adds Fintrax to the Start menu and creates a desktop shortcut.
2. If Windows SmartScreen displays **Windows protected your PC**, verify the download source. Select **More info → Run anyway** only if you choose to continue.
3. Start Fintrax from the Start menu or desktop shortcut.

To update, close Fintrax, download the newest EXE, and run it to upgrade the existing installation. To uninstall, open **Settings → Apps → Installed apps** and remove Fintrax.

### macOS Intel and Apple silicon

1. Download `fintrax-VERSION-macos-x64.dmg` for Intel or `fintrax-VERSION-macos-arm64.dmg` for Apple silicon.
2. Open the DMG and drag `Fintrax.app` to **Applications**.
3. If macOS says the app is from an unidentified developer, verify the download. If you choose to continue, Control-click `Fintrax.app`, select **Open**, then confirm **Open**.

To update, quit Fintrax, open the newest matching DMG, and drag its app into **Applications**, choosing **Replace**. To uninstall, move `Fintrax.app` from Applications to Trash.

### Linux x64

1. Download `fintrax-VERSION-linux-x64.AppImage`.
2. Make it executable and start it:

   ```sh
   chmod +x fintrax-VERSION-linux-x64.AppImage
   ./fintrax-VERSION-linux-x64.AppImage
   ```

Your file manager may ask you to confirm that the download is trusted. AppImage launch may require your distribution's FUSE 2 compatibility package. To update, close Fintrax and replace the old AppImage with the newest one.

Installing, updating, or uninstalling Fintrax does not move or delete your personal data or backups. They are stored separately from the application.

### First launch: personal or demo profile

On first launch, choose **Create personal profile** to start your own setup. If you already have a personal profile, Fintrax opens it. Choose **Try Fintrax in demo mode** to explore fictional sample accounts and transactions instead. The demo profile is isolated from your personal data; demo sync is simulated locally and does not contact a bank or use bank credentials. You can also start the demo from **Settings → Demo profile**.

![General settings in the isolated demo profile, with the demo banner visible](images/en/01-first-launch.png)

## 2. Configure accounts, import data, and sync

Open **Bank Accounts** and choose **Add Account** to set up a bank account. For an online connection, add the bank details and FinTS login ID requested by your bank. A valid German IBAN can be used to look up the bank's FinTS server address; review or enter the address if needed. Your bank password or PIN is requested when you sync and is not stored by Fintrax. Do not put it in notes or other fields.

To import existing data, open **Settings → Import & Export → Import Hibiscus Data** and select a Hibiscus XML backup. It can include accounts, transactions, categories, and rules. A full Hibiscus category export is needed to preserve the complete category hierarchy. Review the import options and result before continuing. Fintrax also supports importing a Fintrax rules export (`.zip` or `.json`) from the same area; this is a rules file, not a full data backup.

Select an account and choose **Sync**, or choose **Sync All** for eligible accounts. Fintrax connects through FinTS and imports transactions available from your bank. Confirm the account and sync report afterward. In demo mode, sync uses the local simulator and adds fictional transactions only.

![Fictional demo bank accounts with sync controls](images/en/02-accounts-sync.png)

## 3. Review and organize transactions

Open **Transactions** to review imported and synced entries. Use account, date, and other filters to narrow the list. Select a transaction's category or labels to assign or change them. Create and manage categories and labels in **Categories & Labels**.

Use **Rules** to categorize transactions automatically by matching transaction details and assigning a category and/or labels. Review the rule conditions and actions before saving. Applying rules to existing transactions previews the proposed changes first; inspect the preview before applying. New imports and syncs do not automatically apply rules, so use the review action when you want rules to organize them.

![Fictional transactions organized with categories and labels](images/en/03-review-transactions.png)

## 4. Protect local data and backups

By default, Fintrax stores your database in `~/.fintrax/data`, backups in `~/.fintrax/backups`, and configuration in `~/.fintrax/fintrax.properties`. On Windows, `~` means your Windows user profile. Use **Settings → Data** or **Settings → Backups** to choose different locations; restart Fintrax for path changes to take effect. In demo mode, the separate root is `~/.fintrax-demo`.

Fintrax maintains a continuous backup mirror and creates a full snapshot at each launch, retaining the 30 newest completed snapshots. The default backup folder is on the same disk as your data; choose another disk or storage location to protect against disk failure. Do not copy live storage folders while Fintrax is running.

App installation, update, and removal do not delete your database or backups.

### Restore data from a full backup

If Fintrax cannot open your data, a storage error appears at startup. Select **Restore backup...**, then choose a completed full backup. Fintrax copies it to a separate location and validates the copy before making it active. The success message shows where the previous data and continuous mirror were preserved.

Check your restored accounts and transactions before deleting either preserved folder. The previous data folder is the original storage that Fintrax could not open; it is kept for troubleshooting and is not used after restore. The archived continuous mirror may contain changes newer than the selected backup. Keep both folders until you have verified the restored data and no longer need anything from the archives. Then you may delete the archived folders shown in the success message. Never delete the active data folder or current `continuous` mirror, and never copy or replace active storage while Fintrax is running.

If no backups are listed, select **Change backup folder...**, choose the folder containing your backups, restart Fintrax, and try again.

![Fictional demo profile backup settings](images/en/04-protect-data.png)
