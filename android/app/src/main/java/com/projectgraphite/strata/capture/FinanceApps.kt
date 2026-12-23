package com.projectgraphite.strata.capture

import android.content.Context
import android.content.pm.PackageManager

class FinanceApp(val packageName: String, val label: String, val group: String)

object FinanceApps {
    private val known = listOf(
        FinanceApp("com.cibeg.ddc1.digitalbanking.live", "CIB", "Banks"),
        FinanceApp("com.ofss.obdx.and.nbe.com.eg", "NBE", "Banks"),
        FinanceApp("com.BanqueMisr.MobileBanking", "Banque Misr", "Banks"),
        FinanceApp("eg.com.qnb.eazymobile", "QNB", "Banks"),
        FinanceApp("com.ADIBEgyptPhone", "ADIB", "Banks"),
        FinanceApp("com.htsu.hsbcpersonalbanking", "HSBC", "Banks"),
        FinanceApp("com.aaib", "AAIB", "Banks"),
        FinanceApp("com.bdc.eg.mobile", "Banque du Caire", "Banks"),
        FinanceApp("hr.asseco.android.intesa.isbd.mbanking.alex", "Alex Bank", "Banks"),
        FinanceApp("enbd.mobilebanking.egyptmobile", "Emirates NBD", "Banks"),
        FinanceApp("com.emeint.android.myservices", "Vodafone Cash", "Wallets"),
        FinanceApp("com.etisalat.flous", "Etisalat Cash", "Wallets"),
        FinanceApp("com.orange.mobinilandme", "Orange Cash", "Wallets"),
        FinanceApp("com.TE.WEWallet", "WE Pay", "Wallets"),
        FinanceApp("com.emeint.android.mwallet", "NBE PhoneCash", "Wallets"),
        FinanceApp("com.egyptianbanks.instapay", "InstaPay", "Wallets"),
        FinanceApp("io.telda.app", "Telda", "Wallets"),
        FinanceApp("com.nsave.app", "nSave", "Wallets"),
        FinanceApp("com.fawry.myfawry", "Fawry", "Apps"),
        FinanceApp("com.amansuperapp", "Aman", "Apps"),
        FinanceApp("com.paypal.android.p2pmobile", "PayPal", "Apps"),
        FinanceApp("com.payoneer.android", "Payoneer", "Apps"),
        FinanceApp("com.efgh.customer", "valU", "Apps"),
        FinanceApp("com.sympl", "Sympl", "Apps"),
        FinanceApp("com.project.imperialcreation.khaznaproject", "Khazna", "Apps"),
    ).associateBy(FinanceApp::packageName)

    fun find(packageName: String): FinanceApp? = known[packageName]

    fun installed(context: Context): List<FinanceApp> = known.values.filter { app ->
        try {
            context.packageManager.getApplicationInfo(app.packageName, 0).enabled
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }
}
