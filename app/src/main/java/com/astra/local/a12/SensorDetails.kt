package com.astra.local.a12

import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable

@Composable fun SensorDetails(d:Desk) {
    val vm = d.vm
    val h = vm.hardware.live()
    val sample = h?.current
    val report = vm.probe.live()?.sensors
    val connected = vm.status.live()=="Connected" && vm.confirmed.live()
    UnitCard {
        TitleIcon(R.drawable.ic_cell,"Android readings")
        Metric("Instantaneous",sample?.nowUa?.let { "${it.signed()} µA" } ?: "Not reported")
        Metric("Average",sample?.averageUa?.let { "${it.signed()} µA" } ?: "Not reported")
        Metric("Charge counter",sample?.counterUah?.let { "$it µAh" } ?: "Not reported")
        if(sample!=null) {
            Metric("Sample window","${sample.windowSeconds} s")
            Metric("Charge change",sample.deltaUah?.let { "${it.signed()} µAh" } ?: "Waiting")
            Metric(sample.kind.label,sample.display(),if(sample.ua==null) Amber else Mint)
            Note(sample.detail)
            if(sample.kind==CurrentKind.NONE && sample.counterUah!=null && sample.windowSeconds<60)
                androidx.compose.material3.LinearProgressIndicator(progress={sample.windowSeconds/60f})
            if(sample.kind==CurrentKind.NONE && sample.windowSeconds>=60)
                Action("Open battery drain tests") { d.nav(Tab.BATTERY) }
        }
        Note("1,000 µA equals 1 mA. Readings refresh every four seconds with Astra open. Keep the charger state unchanged for at least a minute.")
    }
    UnitCard {
        TitleIcon(R.drawable.ic_pulse,"Shizuku snapshot",Sky)
        if (report!=null) {
            Metric("GPU clock",report.gpuText,if(report.best==null) Amber else Mint)
            Metric("KGSL busy sample",report.busyState)
            Note(report.note)
            if(report.best==null) Action("Open graphics diagnostics") { d.nav(Tab.PERFORMANCE) }
            HorizontalDivider(color=Line)
            report.results.forEach { row ->
                Metric(row.label,row.text,if(row.status==ReadStatus.VALUE) White else Amber)
            }
            Note("Read at ${whenLocal(report.at)}. The two raw current readings use the driver's sign convention. Snapshots stay separate from the live meter.")
        }
        if(connected) {
            Action("Refresh sensor snapshot",d.ready(),true) { vm.refreshSensors() }
        } else {
            Note("Optional sensor files require Shizuku. Connect from the top of Tools. Android readings above work independently.")
        }
        Action("Copy sensor report",sample!=null || report!=null) {
            vm.clipboard({ sensorReport(sample,h?.powerSource,h?.charging,report) },d.copy)
        }
        Note("The report includes sensor values and read results only. It omits installed apps and command history.")
    }
}
