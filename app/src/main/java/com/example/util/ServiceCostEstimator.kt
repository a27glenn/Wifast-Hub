package com.example.util


data class ServiceIssueEstimateOption(
    val issueTitle: String,
    val descriptionHint: String,
    val laborMinCentavos: Long,
    val laborMaxCentavos: Long,
    val partsMinCentavos: Long,
    val partsMaxCentavos: Long,
    val standardTravelCentavos: Long,
    val turnaround: String,
    val notes: String
)

data class DeviceTypeEstimateCatalog(
    val deviceType: String,
    val repairCategory: String,
    val issues: List<ServiceIssueEstimateOption>
)

data class ServiceEstimate(
    val deviceType: String,
    val issueTitle: String,
    val repairCategory: String,
    val laborMinCentavos: Long,
    val laborMaxCentavos: Long,
    val partsMinCentavos: Long,
    val partsMaxCentavos: Long,
    val standardTravelCentavos: Long,
    val totalMinCentavos: Long,
    val totalMaxCentavos: Long,
    val turnaround: String,
    val notes: String
) {
    fun formattedTotalRange(): String {
        return "${CurrencyFormatter.formatCentavos(totalMinCentavos)} – ${CurrencyFormatter.formatCentavos(totalMaxCentavos)}"
    }

    fun formattedLaborRange(): String {
        return if (laborMinCentavos == laborMaxCentavos) {
            CurrencyFormatter.formatCentavos(laborMinCentavos)
        } else {
            "${CurrencyFormatter.formatCentavos(laborMinCentavos)} – ${CurrencyFormatter.formatCentavos(laborMaxCentavos)}"
        }
    }

    fun formattedPartsRange(): String {
        return when {
            partsMaxCentavos == 0L -> "₱0.00 (No parts expected)"
            partsMinCentavos == partsMaxCentavos -> CurrencyFormatter.formatCentavos(partsMinCentavos)
            else -> "${CurrencyFormatter.formatCentavos(partsMinCentavos)} – ${CurrencyFormatter.formatCentavos(partsMaxCentavos)}"
        }
    }

    fun summaryNoteForBooking(): String {
        return "Issue: $issueTitle. Standard PH estimate: ${formattedTotalRange()} " +
            "(Labor ${formattedLaborRange()}, Parts ${formattedPartsRange()}, " +
            "Std Travel ${CurrencyFormatter.formatCentavos(standardTravelCentavos)}). $notes"
    }
}

object ServiceCostEstimator {

    val DEVICE_CATALOG: List<DeviceTypeEstimateCatalog> = listOf(
        DeviceTypeEstimateCatalog(
            deviceType = "New Installation Setup",
            repairCategory = "New Installation",
            issues = listOf(
                ServiceIssueEstimateOption(
                    issueTitle = "New PisoWiFi / Hotspot Full Setup",
                    descriptionHint = "Unboxing, ISP modem bridge, portal setup & coin calibration",
                    laborMinCentavos = 900_00L,
                    laborMaxCentavos = 1_500_00L,
                    partsMinCentavos = 250_00L,
                    partsMaxCentavos = 700_00L,
                    standardTravelCentavos = 200_00L,
                    turnaround = "Half day (2–4 hrs)",
                    notes = "Includes outdoor AP mounting, Cat6 run & voucher/coin rate setup."
                ),
                ServiceIssueEstimateOption(
                    issueTitle = "Home / Shop WiFi & LAN Cabling Setup",
                    descriptionHint = "Multi-room Cat6 runs, mesh router or CCTV NVR installation",
                    laborMinCentavos = 1_000_00L,
                    laborMaxCentavos = 2_000_00L,
                    partsMinCentavos = 600_00L,
                    partsMaxCentavos = 1_600_00L,
                    standardTravelCentavos = 200_00L,
                    turnaround = "Half day (3–5 hrs)",
                    notes = "Covers RJ45 termination, PVC molding & speed/coverage verification."
                )
            )
        ),
        DeviceTypeEstimateCatalog(
            deviceType = "PisoWiFi Machine",
            repairCategory = "Pisowifi Repair",
            issues = listOf(
                ServiceIssueEstimateOption(
                    issueTitle = "No Power / Burnt Power Supply",
                    descriptionHint = "Machine won't boot or 12V/5V adapter blew out",
                    laborMinCentavos = 500_00L,
                    laborMaxCentavos = 800_00L,
                    partsMinCentavos = 350_00L,
                    partsMaxCentavos = 750_00L,
                    standardTravelCentavos = 150_00L,
                    turnaround = "Same day (1–3 hrs)",
                    notes = "Includes 12V/5V buck converter and PSU load check."
                ),
                ServiceIssueEstimateOption(
                    issueTitle = "SD Card Corrupted / Portal Re-flash",
                    descriptionHint = "Stuck on boot, captive portal not loading, Ado/LPB image error",
                    laborMinCentavos = 450_00L,
                    laborMaxCentavos = 700_00L,
                    partsMinCentavos = 250_00L,
                    partsMaxCentavos = 500_00L,
                    standardTravelCentavos = 150_00L,
                    turnaround = "1–2 hours",
                    notes = "Covers Class-10 industrial SD card image flash and license restore."
                ),
                ServiceIssueEstimateOption(
                    issueTitle = "Coinslot Jam / VLAN & Mikrotik Config",
                    descriptionHint = "Rejecting new coins, phantom pulse, or connected with no WAN",
                    laborMinCentavos = 400_00L,
                    laborMaxCentavos = 850_00L,
                    partsMinCentavos = 150_00L,
                    partsMaxCentavos = 650_00L,
                    standardTravelCentavos = 150_00L,
                    turnaround = "1–3 hours",
                    notes = "Includes coinslot calibration/swap, USB-to-LAN test & portal routing."
                )
            )
        ),
        DeviceTypeEstimateCatalog(
            deviceType = "Tubig Machine / Water Vendo",
            repairCategory = "Tubig Machine Repair",
            issues = listOf(
                ServiceIssueEstimateOption(
                    issueTitle = "Not Dispensing / Pump or Solenoid Fault",
                    descriptionHint = "Accepts coins but no water flows or pump hums weakly",
                    laborMinCentavos = 450_00L,
                    laborMaxCentavos = 750_00L,
                    partsMinCentavos = 300_00L,
                    partsMaxCentavos = 850_00L,
                    standardTravelCentavos = 150_00L,
                    turnaround = "1–3 hours",
                    notes = "Checks 12V diaphragm pump, solenoid valve, and relay timer board."
                ),
                ServiceIssueEstimateOption(
                    issueTitle = "Coinslot Error / Timer Board Reset",
                    descriptionHint = "Wrong dispense volume, phantom coins, or dead LED timer",
                    laborMinCentavos = 350_00L,
                    laborMaxCentavos = 650_00L,
                    partsMinCentavos = 250_00L,
                    partsMaxCentavos = 700_00L,
                    standardTravelCentavos = 150_00L,
                    turnaround = "1–2 hours",
                    notes = "Includes sensor calibration, timer relay tuning & wiring inspection."
                )
            )
        ),
        DeviceTypeEstimateCatalog(
            deviceType = "Cellphone / Smartphone",
            repairCategory = "Cellphone Repair",
            issues = listOf(
                ServiceIssueEstimateOption(
                    issueTitle = "Cracked LCD / OLED Display Replacement",
                    descriptionHint = "Broken touch screen, black display, or ghost touch",
                    laborMinCentavos = 500_00L,
                    laborMaxCentavos = 900_00L,
                    partsMinCentavos = 1_200_00L,
                    partsMaxCentavos = 4_200_00L,
                    standardTravelCentavos = 150_00L,
                    turnaround = "Same day (1–3 hrs)",
                    notes = "Final screen part cost depends on exact phone brand and model."
                ),
                ServiceIssueEstimateOption(
                    issueTitle = "Battery / Charging Port Replacement",
                    descriptionHint = "Bloated battery, fast drain, or loose USB-C/Lightning port",
                    laborMinCentavos = 400_00L,
                    laborMaxCentavos = 700_00L,
                    partsMinCentavos = 450_00L,
                    partsMaxCentavos = 1_400_00L,
                    standardTravelCentavos = 150_00L,
                    turnaround = "1–2 hours",
                    notes = "Includes sub-board flex check and fast-charging wattage test."
                )
            )
        ),
        DeviceTypeEstimateCatalog(
            deviceType = "Aircon Unit (Split / Window)",
            repairCategory = "Aircon Repair",
            issues = listOf(
                ServiceIssueEstimateOption(
                    issueTitle = "General Cleaning & Drain Flush",
                    descriptionHint = "Weak airflow, water dripping indoors, or musty odor",
                    laborMinCentavos = 650_00L,
                    laborMaxCentavos = 1_200_00L,
                    partsMinCentavos = 0L,
                    partsMaxCentavos = 200_00L,
                    standardTravelCentavos = 200_00L,
                    turnaround = "1.5–3 hours",
                    notes = "Covers pressure-wash coil cleaning, blower disinfection & drain clear."
                ),
                ServiceIssueEstimateOption(
                    issueTitle = "Not Cooling / Capacitor, PCB or Freon Check",
                    descriptionHint = "Fan runs warm, outdoor unit trips, or error code blinking",
                    laborMinCentavos = 800_00L,
                    laborMaxCentavos = 1_500_00L,
                    partsMinCentavos = 450_00L,
                    partsMaxCentavos = 2_400_00L,
                    standardTravelCentavos = 200_00L,
                    turnaround = "2–4 hours",
                    notes = "Includes amp draw test, capacitor/thermistor check & refrigerant gauge check."
                )
            )
        ),
        DeviceTypeEstimateCatalog(
            deviceType = "Electronics / CCTV / Printer",
            repairCategory = "Electronics Repair",
            issues = listOf(
                ServiceIssueEstimateOption(
                    issueTitle = "CCTV No Video / DVR & Printer Service",
                    descriptionHint = "Camera offline, ink pad reset, or power board failure",
                    laborMinCentavos = 450_00L,
                    laborMaxCentavos = 900_00L,
                    partsMinCentavos = 150_00L,
                    partsMaxCentavos = 850_00L,
                    standardTravelCentavos = 150_00L,
                    turnaround = "1.5–3 hours",
                    notes = "Covers BNC/balun replacement, 12V PSU swap, or printhead flush."
                ),
                ServiceIssueEstimateOption(
                    issueTitle = "TV / Inverter / Amplifier Board Repair",
                    descriptionHint = "No power, standby blink, or burnt MOSFET/capacitor",
                    laborMinCentavos = 600_00L,
                    laborMaxCentavos = 1_100_00L,
                    partsMinCentavos = 250_00L,
                    partsMaxCentavos = 1_500_00L,
                    standardTravelCentavos = 150_00L,
                    turnaround = "1–2 days",
                    notes = "Component-level soldering and load stress testing."
                )
            )
        ),
        DeviceTypeEstimateCatalog(
            deviceType = "Desktop / Laptop PC",
            repairCategory = "Computer Repair",
            issues = listOf(
                ServiceIssueEstimateOption(
                    issueTitle = "OS Reformat, Drivers & Tune-Up",
                    descriptionHint = "Slow boot, malware, BSOD, or corrupted Windows/Linux",
                    laborMinCentavos = 500_00L,
                    laborMaxCentavos = 850_00L,
                    partsMinCentavos = 0L,
                    partsMaxCentavos = 0L,
                    standardTravelCentavos = 150_00L,
                    turnaround = "2–3 hours",
                    notes = "Includes clean OS install, essential drivers, and thermal check."
                ),
                ServiceIssueEstimateOption(
                    issueTitle = "No Display / RAM, SSD or PSU Swap",
                    descriptionHint = "PC powers on with no display or failing storage drive",
                    laborMinCentavos = 550_00L,
                    laborMaxCentavos = 950_00L,
                    partsMinCentavos = 900_00L,
                    partsMaxCentavos = 2_800_00L,
                    standardTravelCentavos = 150_00L,
                    turnaround = "Same day (2–4 hrs)",
                    notes = "Hardware diagnostics plus SSD/RAM/PSU component installation."
                )
            )
        ),
        DeviceTypeEstimateCatalog(
            deviceType = "Other Technical Device",
            repairCategory = "Other",
            issues = listOf(
                ServiceIssueEstimateOption(
                    issueTitle = "On-Site Inspection & Diagnostics",
                    descriptionHint = "General electronic, POS, or smart device troubleshooting",
                    laborMinCentavos = 450_00L,
                    laborMaxCentavos = 850_00L,
                    partsMinCentavos = 0L,
                    partsMaxCentavos = 500_00L,
                    standardTravelCentavos = 150_00L,
                    turnaround = "1–2 hours",
                    notes = "Final parts quote submitted before chargeable repair begins."
                ),
                ServiceIssueEstimateOption(
                    issueTitle = "Preventive Maintenance & Calibration",
                    descriptionHint = "Cleaning, firmware backup & surge protection check",
                    laborMinCentavos = 500_00L,
                    laborMaxCentavos = 900_00L,
                    partsMinCentavos = 100_00L,
                    partsMaxCentavos = 350_00L,
                    standardTravelCentavos = 150_00L,
                    turnaround = "1.5–2.5 hours",
                    notes = "Includes full diagnostic checklist and post-service testing."
                )
            )
        )
    )

    fun deviceTypes(): List<String> = DEVICE_CATALOG.map { it.deviceType }

    fun issuesForDevice(deviceType: String): List<ServiceIssueEstimateOption> {
        return DEVICE_CATALOG.firstOrNull { it.deviceType == deviceType }?.issues
            ?: DEVICE_CATALOG.first().issues
    }

    fun estimateFor(deviceType: String, issueTitle: String): ServiceEstimate {
        val catalog = DEVICE_CATALOG.firstOrNull { it.deviceType == deviceType }
            ?: DEVICE_CATALOG.first()
        val option = catalog.issues.firstOrNull { it.issueTitle == issueTitle }
            ?: catalog.issues.first()
        val totalMin = option.laborMinCentavos + option.partsMinCentavos + option.standardTravelCentavos
        val totalMax = option.laborMaxCentavos + option.partsMaxCentavos + option.standardTravelCentavos
        return ServiceEstimate(
            deviceType = catalog.deviceType,
            issueTitle = option.issueTitle,
            repairCategory = catalog.repairCategory,
            laborMinCentavos = option.laborMinCentavos,
            laborMaxCentavos = option.laborMaxCentavos,
            partsMinCentavos = option.partsMinCentavos,
            partsMaxCentavos = option.partsMaxCentavos,
            standardTravelCentavos = option.standardTravelCentavos,
            totalMinCentavos = totalMin,
            totalMaxCentavos = totalMax,
            turnaround = option.turnaround,
            notes = option.notes
        )
    }
}
