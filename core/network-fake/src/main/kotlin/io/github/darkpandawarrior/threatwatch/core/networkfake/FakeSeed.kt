package io.github.darkpandawarrior.threatwatch.core.networkfake

import java.time.Duration
import java.time.Instant
import kotlin.random.Random

/** Fixed ids, so a hand-sent push can open seeded data. The README documents the subscription and window ids. */
object FakeSeed {
    const val SUBSCRIPTION_ID = "8127922c-a1f5-47c1-ac3e-9886058a9dce"
    const val WINDOW_ID = "0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10"
    const val ALL_SUBSCRIPTION_ID = "13ece4e4-3007-48df-95e2-face400a0ae1"
    const val HEALTHCARE_SUBSCRIPTION_ID = "cc82c80f-4f8f-4ff4-8faa-92f71fb71a8a"
}

internal val SECTIONS: List<Pair<String, String>> =
    listOf(
        "general_threat_activity" to "General Threat Activity",
        "geopolitical_nation_state_watch" to "Geopolitical / Nation-State Watch",
        "incidents_and_breaches" to "Incidents and Breaches",
        "law_enforcement_takedowns" to "Law Enforcement & Takedowns",
        "notable_vulnerabilities" to "Notable Vulnerabilities",
        "ransomware_activity" to "Ransomware Activity",
        "third_party_supply_chain_risk" to "Third-Party / Supply Chain Risk",
    )

internal val SECTION_LABELS: Map<String, String> = SECTIONS.toMap()

/** One story as the server holds it. [confidence] is filterable (`confidence=`) but absent from the documented payload. */
internal data class FakeStory(
    val key: String,
    val title: String,
    val summary: String,
    val source: String,
    val sourceUrl: String,
    val tlp: String,
    val confidence: String,
    val isRansomware: Boolean,
    val sectionKey: String,
    val actorNames: List<String>,
    val malware: List<String>,
    val tools: List<String>,
    val techniques: List<String>,
    val cves: List<String>,
    val vendors: List<String>,
    val products: List<String>,
    val targetSectors: List<String>,
    val targetCountries: List<String>,
    val publishedAt: Instant,
    val analystObservation: String,
    val atAGlance: String,
    val howTheAttackWorks: String,
    val readTimeMinutes: Int,
) {
    val sectionLabel: String get() = SECTION_LABELS.getValue(sectionKey)
}

private class ActorProfile(val name: String, val malware: String, val tools: List<String>, val techniques: List<String>)

private val RANSOM_ACTORS =
    listOf(
        ActorProfile("LockBit", "LockBit 3.0", listOf("Cobalt Strike", "Rclone"), listOf("T1486", "T1490", "T1567")),
        ActorProfile("BlackCat", "ALPHV", listOf("Mimikatz", "PsExec"), listOf("T1486", "T1021", "T1078")),
        ActorProfile("Akira", "Akira", listOf("AnyDesk", "Advanced IP Scanner"), listOf("T1486", "T1133", "T1021")),
        ActorProfile("Play", "Play", listOf("Cobalt Strike", "WinRAR"), listOf("T1486", "T1059", "T1560")),
        ActorProfile("RansomHub", "RansomHub", listOf("Mimikatz", "Rclone"), listOf("T1486", "T1078", "T1567")),
        ActorProfile("Medusa", "Medusa", listOf("PsExec", "SoftPerfect Network Scanner"), listOf("T1486", "T1190", "T1021")),
        ActorProfile("Black Basta", "QakBot", listOf("Cobalt Strike", "Mimikatz"), listOf("T1566", "T1486", "T1105")),
        ActorProfile("Cl0p", "Cl0p", listOf("MOVEit exploit", "Rclone"), listOf("T1190", "T1486", "T1567")),
    )

private val STATE_ACTORS =
    listOf(
        ActorProfile("APT29", "WellMess", listOf("Cobalt Strike", "AdFind"), listOf("T1566", "T1078", "T1027")),
        ActorProfile("Lazarus Group", "AppleJeus", listOf("Mimikatz", "PuTTY"), listOf("T1566", "T1195", "T1105")),
        ActorProfile("Volt Typhoon", "KV-botnet", listOf("netsh", "Impacket"), listOf("T1190", "T1133", "T1078")),
        ActorProfile("Sandworm", "Industroyer2", listOf("PsExec", "RomCom"), listOf("T1059", "T1485", "T1021")),
        ActorProfile("Kimsuky", "BabyShark", listOf("PowerShell Empire", "Mimikatz"), listOf("T1566", "T1059", "T1204")),
        ActorProfile("MuddyWater", "POWERSTATS", listOf("Ligolo", "ScreenConnect"), listOf("T1566", "T1219", "T1059")),
        ActorProfile("APT41", "ShadowPad", listOf("Cobalt Strike", "Mimikatz"), listOf("T1190", "T1195", "T1105")),
        ActorProfile("Salt Typhoon", "Demodex", listOf("JumbledPath", "Impacket"), listOf("T1190", "T1078", "T1027")),
        ActorProfile("Turla", "Kazuar", listOf("Mimikatz", "Cobalt Strike"), listOf("T1566", "T1105", "T1027")),
        ActorProfile("OilRig", "Helminth", listOf("PowerShell Empire", "ngrok"), listOf("T1566", "T1059", "T1078")),
    )

private val CRIME_ACTORS =
    listOf(
        ActorProfile("FIN7", "Carbanak", listOf("Cobalt Strike", "PowerShell Empire"), listOf("T1566", "T1204", "T1059")),
        ActorProfile("Scattered Spider", "RedLine Stealer", listOf("AnyDesk", "Mimikatz"), listOf("T1078", "T1566", "T1133")),
        ActorProfile("TA505", "FlawedGrace", listOf("Cobalt Strike", "Mimikatz"), listOf("T1566", "T1105", "T1204")),
        ActorProfile("Lumma Operators", "Lumma Stealer", listOf("Telegram bot"), listOf("T1204", "T1555", "T1567")),
    )

private class VendorProduct(val vendor: String, val product: String)

private val VENDOR_PRODUCTS =
    listOf(
        VendorProduct("Fortinet", "FortiOS"), VendorProduct("Ivanti", "Connect Secure"),
        VendorProduct("Palo Alto Networks", "PAN-OS"), VendorProduct("Citrix", "NetScaler Gateway"),
        VendorProduct("Microsoft", "Exchange Server"), VendorProduct("Cisco", "IOS XE"),
        VendorProduct("VMware", "ESXi"), VendorProduct("Atlassian", "Confluence"),
        VendorProduct("SonicWall", "SMA 100"), VendorProduct("Veeam", "Backup & Replication"),
        VendorProduct("Progress", "MOVEit Transfer"), VendorProduct("GitLab", "GitLab CE"),
        VendorProduct("SAP", "NetWeaver"), VendorProduct("Zimbra", "Collaboration Suite"),
        VendorProduct("F5", "BIG-IP"), VendorProduct("Juniper", "Junos OS"),
        VendorProduct("Check Point", "Quantum Gateway"), VendorProduct("Oracle", "WebLogic Server"),
    )

private val SECTORS =
    listOf("Healthcare", "Finance", "Government", "Manufacturing", "Energy", "Education", "Telecommunications", "Retail", "Transportation", "Technology")

private val COUNTRIES =
    listOf("India", "United States", "United Kingdom", "Germany", "Japan", "Australia", "Brazil", "Singapore", "South Korea", "Indonesia", "Canada", "France", "Netherlands", "Ireland", "Israel")

private val GENERIC_MALWARE = listOf("AsyncRAT", "RedLine Stealer", "Lumma Stealer", "QakBot", "IcedID", "Remcos", "Agent Tesla", "DarkGate")

private val SOURCES = listOf("rss_feed", "vendor_advisory", "gov_cert", "research_blog", "news_wire")

/** A headline that names a kind of victim fixes the story's sector, so the two never disagree. */
private val SECTOR_NAMED_BY =
    listOf(
        "Retailer" to "Retail", "Airline" to "Transportation", "University" to "Education",
        "Telecom provider" to "Telecommunications", "Insurance firm" to "Finance", "Logistics group" to "Transportation",
        "Software maker" to "Technology", "Municipality" to "Government", "manufacturer" to "Manufacturing",
        "government ministries" to "Government", "defence suppliers" to "Manufacturing",
    )

private val ENCRYPTORS = listOf("LockBit 3.0", "ALPHV", "Akira", "Play", "RansomHub", "Medusa", "Cl0p")

/** Headlines that only make sense for one kind of malware. */
private val MALWARE_NAMED_BY =
    listOf(
        "{malware} encryptor" to ENCRYPTORS,
        "Decryption keys for {malware}" to ENCRYPTORS,
        "{malware} loader" to listOf("QakBot", "IcedID", "DarkGate"),
        "Typosquatted" to listOf("RedLine Stealer", "Lumma Stealer", "Agent Tesla"),
        "{malware} service" to GENERIC_MALWARE,
        "{malware} infrastructure" to GENERIC_MALWARE,
        "Wiper malware" to listOf("CaddyWiper", "HermeticWiper"),
    )

/** Headlines about ransomware crews, which a state actor cannot stand in for. */
private val RANSOM_ONLY = listOf("{actor} affiliate", "{actor} developer", "Decryption keys")

/** Headlines about network appliances, which server software cannot stand in for. */
private val APPLIANCE_ONLY = listOf("{product} devices", "replacement parts", "take over appliances", "exposes devices", "affiliates exploit {product}")

private val APPLIANCES = setOf("FortiOS", "Connect Secure", "PAN-OS", "NetScaler Gateway", "IOS XE", "SMA 100", "BIG-IP", "Junos OS", "Quantum Gateway")

/** (headline, at-a-glance line) per section, eleven each. `{x}` placeholders are filled from the story's own entities. */
private val TEMPLATES: Map<String, List<Pair<String, String>>> =
    mapOf(
        "general_threat_activity" to listOf(
            "Post-exploitation shifts to {tool} in {actor} intrusions on {sector} networks" to "Defenders report a change in tooling after initial access, with {tool} replacing the group's older loaders.",
            "Phishing kits impersonating {vendor} sign-in pages surge against {sector} staff" to "Reverse-proxy kits that relay one-time codes are being sold to low-skill operators.",
            "Infostealer campaign abuses malvertising to target {country} users" to "Sponsored search results lead to a trojanised installer that harvests browser sessions.",
            "New {malware} loader variant evades endpoint detection in {sector} intrusions" to "The update adds sleep obfuscation and a new packer, cutting detections across several products.",
            "Botnet built on compromised {product} devices fuels credential-stuffing waves" to "Unpatched edge devices are being enrolled as residential-looking proxies.",
            "{actor} reuses {tool} infrastructure in a fresh campaign against {country}" to "Overlaps in command-and-control hosting tie the new activity to earlier operations.",
            "Researchers detail {malware} activity targeting {sector} organisations" to "A new write-up documents the malware's configuration, persistence and exfiltration channel.",
            "QR-code phishing wave targets {sector} employees in {country}" to "Codes embedded in PDF attachments route victims around email link scanning.",
            "Credential-harvesting campaign spoofs {vendor} security alerts" to "Fake account-lockout notices lead to pages that capture credentials and session cookies.",
            "Scanning activity spikes against exposed {product} instances" to "Honeypots saw a tenfold rise in probes within a day of a public exploit write-up.",
            "DDoS campaign hits {sector} services across {country}" to "Short, high-volume bursts overwhelmed several providers before mitigation caught up.",
        ),
        "geopolitical_nation_state_watch" to listOf(
            "{actor} targets {sector} entities in {country} ahead of regional talks" to "Spearphishing themed around the summit agenda is reaching officials and advisers.",
            "State-linked intrusion set expands espionage against {country} government ministries" to "Analysts link the activity to {actor} through shared tooling and victimology.",
            "{country} attributes disruptive attack on {sector} provider to {actor}" to "Officials said the intrusion was prepared months in advance and timed for maximum disruption.",
            "{actor} deploys {malware} against defence suppliers in {country}" to "The implant is delivered through trojanised job-offer documents sent to engineers.",
            "Joint advisory warns of {actor} pre-positioning inside {sector} networks" to "Agencies urge operators to hunt for living-off-the-land activity on edge devices.",
            "Hack-and-leak activity linked to {actor} resurfaces before {country} vote" to "Fabricated documents mixed with real stolen material are being seeded on social platforms.",
            "Sanctions announced against individuals tied to {actor} operations" to "Treasury and partner agencies named developers and infrastructure providers.",
            "{actor} lures reference diplomatic summit in {country}" to "Decoy invitations carry a downloader that profiles the victim before deploying {malware}.",
            "Wiper malware {malware} hits {sector} organisations amid regional tensions" to "Victims report overwritten boot records and wiped backups within minutes of execution.",
            "{actor} abuses cloud storage for command and control in {country} campaign" to "Traffic blends in with legitimate sync clients, complicating network detection.",
            "Cyber-espionage group {actor} steps up phishing of think-tank researchers" to "Targets are invited to fake webinars hosted on lookalike conferencing domains.",
        ),
        "incidents_and_breaches" to listOf(
            "{sector} provider in {country} confirms data breach affecting customers" to "The company said an unauthorised party copied files from a legacy file server.",
            "Retailer discloses payment-card skimmer on checkout pages" to "Injected JavaScript captured card details for several weeks before it was removed.",
            "{country} {sector} provider restores services after cyber incident" to "Systems were taken offline as a precaution while forensic work continued.",
            "Third-party breach exposes records of {sector} clients" to "A service provider's compromised account gave attackers access to customer exports.",
            "Airline reports unauthorised access to loyalty-programme accounts" to "Credential stuffing allowed attackers to view profile data and redeem points.",
            "University suspends systems after {actor} intrusion" to "Classes moved online while the incident team rebuilt affected servers.",
            "Telecom provider investigates leak of subscriber data" to "A sample posted on a criminal forum includes names, numbers and plan details.",
            "Insurance firm notifies customers of employee-account compromise" to "A phished mailbox was used to access policy documents over several days.",
            "Logistics group diverts shipments after systems outage" to "Staff reverted to manual processes while IT teams worked to restore the network.",
            "Software maker confirms source code theft from build server" to "The company is rotating signing keys and auditing recent releases.",
            "Municipality in {country} pays for recovery after ransomware attack" to "Council services were degraded for nearly two weeks; some data remains unrecovered.",
        ),
        "law_enforcement_takedowns" to listOf(
            "Europol-coordinated operation dismantles {malware} infrastructure" to "Servers were seized across several countries and the control panel taken offline.",
            "Police arrest suspected {actor} affiliate in {country}" to "Officers seized devices and cryptocurrency wallets during a dawn raid.",
            "Authorities seize darknet marketplace selling stolen credentials" to "The takedown notice replaced the site's homepage and lists the agencies involved.",
            "Court unseals indictment against {actor} developer" to "Prosecutors allege the defendant built and maintained the group's encryptor.",
            "International action disrupts botnet of compromised {product} devices" to "Investigators pushed a cleanup command to infected hosts under court order.",
            "Bulletproof hosting provider taken offline in coordinated raid" to "The provider had hosted malware panels and phishing infrastructure for years.",
            "Extradition approved for alleged operator of {malware} service" to "The suspect is accused of renting access to the malware to affiliates.",
            "Crypto mixer used by ransomware crews seized by {country} authorities" to "Investigators traced laundered ransom payments through the service.",
            "Joint task force recovers funds stolen in {sector} business email compromise" to "Banks froze accounts quickly enough to return most of the transferred amount.",
            "Operators of phishing-as-a-service platform arrested in {country}" to "The platform sold ready-made kits for impersonating banks and delivery firms.",
            "Decryption keys for {malware} released after server seizure" to "Victims can now recover files using a free tool published by investigators.",
        ),
        "notable_vulnerabilities" to listOf(
            "{vendor} patches actively exploited zero-day in {product} ({cve})" to "The flaw allows remote code execution and was used in targeted attacks before the fix.",
            "Critical authentication bypass in {product} lets attackers take over appliances ({cve})" to "Exploit code is public and scanning for vulnerable devices has begun.",
            "Proof-of-concept released for remote code execution flaw in {product}" to "Researchers published a working exploit days after the vendor advisory.",
            "CISA adds {product} flaw to Known Exploited Vulnerabilities catalogue" to "Federal agencies have a short deadline to apply the vendor's mitigation.",
            "{vendor} warns of unauthenticated command injection in {product}" to "The bug sits in a management interface that should not face the internet.",
            "Heap overflow in {product} exposes devices to remote takeover" to "Successful exploitation requires no credentials and leaves few traces.",
            "Mass exploitation of {product} vulnerability begins hours after disclosure" to "Telemetry shows opportunistic scanning followed by web-shell deployment.",
            "Path traversal in {product} leaks configuration and credentials ({cve})" to "Attackers read backup files and reuse stored secrets to move laterally.",
            "Privilege escalation flaw in {product} fixed in out-of-band update" to "A local attacker could gain administrator rights on affected servers.",
            "{vendor} patch for {product} found incomplete, second bypass published" to "The follow-up fix closes a variant discovered by independent researchers.",
            "Researchers chain two {product} bugs for unauthenticated takeover" to "The combination turns a low-severity information leak into full compromise.",
        ),
        "ransomware_activity" to listOf(
            "{actor} adds {n} new victims to leak site in a single week" to "The surge follows a run of intrusions through exposed remote-access services.",
            "{actor} affiliates exploit {product} to deploy {malware} in {sector}" to "Intrusions begin with the edge-device flaw and end with mass encryption of file servers.",
            "New {malware} encryptor targets VMware ESXi hosts" to "A Linux build shuts down virtual machines before encrypting their disks.",
            "Ransomware attack halts production at {country} manufacturer" to "Plants stopped lines while the company isolated systems and assessed the damage.",
            "{actor} leaks data after {sector} victim refuses ransom demand" to "The stolen archive was posted on the group's leak site after negotiations stalled.",
            "Double-extortion crew {actor} rebrands and resumes attacks" to "Infrastructure and negotiation scripts match the earlier brand almost exactly.",
            "Ransom payments fall as {sector} victims refuse to negotiate" to "Incident responders report fewer payments and more reliance on restored backups.",
            "{actor} claims attack on {sector} firm in {country}" to "The group listed the company and published sample documents as proof.",
            "Ransomware crew abuses {tool} to disable security tools before encryption" to "Defenders are advised to alert on driver loads and service-stop commands.",
            "Initial access brokers sell {sector} network access to {actor} affiliates" to "Listings advertise VPN credentials and domain-admin rights for sale.",
            "{actor} targets backup servers first to block recovery" to "Operators delete snapshots and volumes before launching the encryptor.",
        ),
        "third_party_supply_chain_risk" to listOf(
            "Malicious npm packages steal developer credentials from CI pipelines" to "The packages run an install script that reads environment variables and posts them out.",
            "Compromised update channel for {product} delivers backdoor" to "A signed but malicious build was served to a subset of customers for several days.",
            "Software vendor support-portal breach puts customer environments at risk" to "Uploaded diagnostic bundles may have contained tokens and configuration secrets.",
            "Managed service provider compromise cascades to downstream clients" to "Attackers used remote-management tooling to push ransomware to customers.",
            "Typosquatted PyPI packages deliver {malware}" to "Names one character off popular libraries lured developers into installing them.",
            "Open-source maintainer account hijacked to publish trojanised release" to "The release was live for hours before registry staff removed it.",
            "Browser extension update turns into data-harvesting tool" to "A sale of the extension to a new owner preceded the malicious update.",
            "Payroll software vendor breach exposes {sector} employee data" to "Customers are notifying staff after the vendor confirmed unauthorised access.",
            "CI workflow flaw lets attackers exfiltrate repository secrets" to "A mis-scoped trigger allowed pull requests from forks to run with write tokens.",
            "Firmware supply-chain implant found in {product} replacement parts" to "Analysis of refurbished units revealed an extra service phoning home.",
            "Cloud-hosting reseller breach exposes access keys of {sector} tenants" to "Customers are urged to rotate credentials and review audit logs.",
        ),
    )

/**
 * The at-a-glance lines of the stories published while the app runs, one per template in [TEMPLATES] order, so that a
 * new story never repeats the line of a seeded one.
 */
private val PUBLISHED_GLANCE: Map<String, List<String>> =
    mapOf(
        "general_threat_activity" to listOf(
            "Incident teams see the swap on hosts first reached weeks earlier, so older detections no longer fire.",
            "Stolen sessions are replayed within minutes, before a password reset takes effect.",
            "Ads for popular utilities lead to copycat download pages that look like the publisher's own.",
            "Samples now wait several minutes before unpacking, which outlasts many sandbox runs.",
            "Login attempts arrive from home broadband ranges, so blocking by network reputation misses them.",
            "Servers and certificates seen before have been brought back with only small changes.",
            "Indicators and a configuration extractor were shared so defenders can hunt for older infections.",
            "Scanning the code moves the victim to a personal phone, outside company web filtering.",
            "The messages copy the layout of real warnings and push the reader to act within the hour.",
            "Most probes come from rented cloud hosts and look for the administration page.",
            "Traffic came in waves from several regions, which made simple rate limits less useful.",
        ),
        "geopolitical_nation_state_watch" to listOf(
            "Lures carry draft agendas and attendee lists that would interest only a narrow set of people.",
            "New victims share the same staging server, with first access dating back several months.",
            "The public statement names the unit believed responsible and publishes indicators for defenders.",
            "Engineers who open the file are profiled first, and only chosen machines get the implant.",
            "The advisory lists dormant accounts and router changes that owners should check for.",
            "Reporters were sent samples first, with a few altered pages hidden among genuine ones.",
            "The listed people and firms lose access to banking and hosting in the sanctioning countries.",
            "Invitations are addressed by name and follow up on a real public event.",
            "Recovery depends on offline copies, since the damage cannot be undone by paying anyone.",
            "Commands are hidden in ordinary file uploads to a widely used storage service.",
            "The messages arrive after a friendly first exchange, which lowers the reader's guard.",
        ),
        "incidents_and_breaches" to listOf(
            "Notices to affected people say names and contact details were in the copied files.",
            "Shoppers who paid during the period are asked to check their statements and replace cards.",
            "Most services are back, with a few internal tools still being rebuilt from backups.",
            "The exports held contact and contract details, and the account has since been disabled.",
            "Affected members were forced to reset passwords and had missing points restored.",
            "Exams and enrolment deadlines were moved while accounts were reissued.",
            "The company has not said how many records are involved and is checking the sample.",
            "The mailbox rules that hid the intruder's messages have been removed.",
            "Customers were warned of late deliveries, with priority given to medical and food loads.",
            "Customers are told to verify the signatures on any build downloaded this quarter.",
            "Residents could not pay bills or book services online while systems were rebuilt.",
        ),
        "law_enforcement_takedowns" to listOf(
            "Infected machines that still call home are now answered by servers the police control.",
            "The suspect is due in court, and investigators are tracing payments from the wallets.",
            "Account records taken from the servers are being used to identify buyers and sellers.",
            "The charges list intrusions at dozens of organisations over several years.",
            "Owners of affected devices will be told by their internet providers to update them.",
            "Customers of the service are now being contacted or investigated in several countries.",
            "The person is expected to face charges once transferred, after a lengthy appeal.",
            "Servers, domains and a sum in cryptocurrency were taken in the same action.",
            "Investigators say fast reporting by the victim made the recovery possible.",
            "Lists of targeted accounts found on the servers have been passed to the banks.",
            "The tool works on files locked by recent versions and does not remove the infection itself.",
        ),
        "notable_vulnerabilities" to listOf(
            "An update is available now, and administrators are asked to check logs from before patching.",
            "Owners who cannot update today should take the management page off the internet.",
            "Copies of the exploit are already being adapted, which shortens the time left to patch.",
            "The listing confirms real attacks, so it is worth treating as urgent outside government too.",
            "A fixed release is out, and a configuration change blocks the attack until it is installed.",
            "Crashes and restarts of the service may be the only sign that an attempt was made.",
            "Devices patched late should be checked for unfamiliar files before being trusted again.",
            "Any password or key stored in those files should be replaced after updating.",
            "The vendor released the fix ahead of its schedule and rates the flaw high severity.",
            "Those who applied the first update need to apply the second one as well.",
            "Neither bug needed an urgent fix alone, which left many systems unpatched.",
        ),
        "ransomware_activity" to listOf(
            "Several of the listed organisations had already reported outages in the days before.",
            "Responders found the same scheduled tasks and accounts across separate victims.",
            "Hosts reachable from office networks are most at risk, especially with shared passwords.",
            "Orders are being rerouted to other sites and no restart date has been given.",
            "Staff and customers named in the files are being told what was exposed.",
            "Some former victims have been approached again under the new name.",
            "More organisations now test restores, which reduces the pressure an attacker can apply.",
            "The company has not confirmed the claim and says it is still investigating.",
            "A signed but vulnerable driver is loaded to stop the protection agents.",
            "Sellers quote prices by company revenue and often offer the same access twice.",
            "Offline or immutable copies were the only ones to survive in recent cases.",
        ),
        "third_party_supply_chain_risk" to listOf(
            "Any secret present on a build machine that installed them should be rotated.",
            "Customers should compare installed versions with the list and rebuild affected hosts.",
            "The vendor has removed old uploads and is contacting those whose files were read.",
            "One stolen technician login was enough to reach many separate organisations.",
            "The packages were removed after reports, but copies may remain in private mirrors.",
            "Projects that pinned the earlier version were not affected.",
            "The extension asks for no new permissions, so users saw no warning.",
            "Bank details were not in the affected system, the vendor says, though checks continue.",
            "Teams should limit token permissions and review recent runs started from forks.",
            "Buyers are advised to source spares from authorised channels and verify firmware.",
            "Access logs show the keys being tested from unfamiliar addresses.",
        ),
    )

private val SUMMARY_TAIL: Map<String, List<String>> =
    mapOf(
        "general_threat_activity" to listOf(
            "Analysts expect the technique to spread as the tooling is shared in criminal forums.",
            "Security teams are advised to review detections for the behaviours described and block the published indicators.",
        ),
        "geopolitical_nation_state_watch" to listOf(
            "Government agencies and defenders in affected sectors are advised to review exposed services and email defences.",
            "Attribution is based on infrastructure overlap and tooling, and is assessed with moderate confidence.",
        ),
        "incidents_and_breaches" to listOf(
            "The organisation has notified regulators and engaged external responders; the full scope is still being determined.",
            "Affected individuals are being offered credit monitoring and advised to watch for phishing that references the incident.",
        ),
        "law_enforcement_takedowns" to listOf(
            "Agencies said the action is part of a longer investigation and further arrests are possible.",
            "Researchers cautioned that operators often rebuild quickly, so defenders should keep the published indicators in blocklists.",
        ),
        "notable_vulnerabilities" to listOf(
            "Administrators should apply the vendor's fixed versions immediately or follow the published mitigation.",
            "Organisations that exposed the affected interface to the internet should assume compromise and hunt for persistence.",
        ),
        "ransomware_activity" to listOf(
            "Offline, tested backups and rapid patching of internet-facing systems remain the most effective defences.",
            "Responders recommend segmenting backup infrastructure and monitoring for mass file-access and service-stop activity.",
        ),
        "third_party_supply_chain_risk" to listOf(
            "Customers should audit recent updates, rotate credentials and pin dependencies to known-good versions.",
            "Vendors are being urged to publish software bills of materials so affected builds can be identified faster.",
        ),
    )

private val HOW_IT_WORKS: Map<String, List<String>> =
    mapOf(
        "general_threat_activity" to listOf(
            "The operator gains a foothold through phishing or an exposed service, drops a loader, then pulls down tooling for credential theft and lateral movement.",
            "A lure delivers a script that fetches the payload in memory, persists through a scheduled task and beacons to a rotating set of domains.",
        ),
        "geopolitical_nation_state_watch" to listOf(
            "Operators send tailored lures, harvest credentials, then use valid accounts and edge devices to stay quiet while collecting documents.",
            "Access is gained through an internet-facing appliance; the group then tunnels traffic through compromised routers to blend in with normal activity.",
        ),
        "incidents_and_breaches" to listOf(
            "An attacker used stolen credentials against a service without multi-factor authentication, then copied data from a file share.",
            "A vulnerable internet-facing server gave the intruder a web shell, from which they moved to the data store and staged an archive for exfiltration.",
        ),
        "law_enforcement_takedowns" to listOf(
            "Investigators mapped the control servers through hosting records and payment trails, then obtained orders to seize them in parallel.",
            "Telemetry from a cooperating provider identified the operators; coordinated raids and domain seizures followed.",
        ),
        "notable_vulnerabilities" to listOf(
            "A crafted request reaches an exposed endpoint, bypasses a missing check and runs attacker-controlled commands with high privileges.",
            "The attacker sends malformed input that corrupts memory in a network service, then redirects execution to a payload staged on the device.",
        ),
        "ransomware_activity" to listOf(
            "Initial access through a remote-access service or phished account, credential theft, domain-wide deployment of the encryptor, and data staged for leak-site extortion.",
            "Affiliates disable security tooling, delete backups, exfiltrate sensitive files to cloud storage and then encrypt servers and hypervisors.",
        ),
        "third_party_supply_chain_risk" to listOf(
            "Attackers compromise a trusted publisher or account, ship a malicious update, and wait for downstream customers to install it automatically.",
            "A poisoned dependency runs code at install time, harvests tokens and secrets from the build environment, and sends them to a remote server.",
        ),
    )

private val OBSERVATION: Map<String, List<String>> =
    mapOf(
        "general_threat_activity" to listOf("Low novelty on its own, but the tooling change shortens our detection window; worth a hunt.", "Consistent with the cluster tracked since last quarter; no new indicators of consequence."),
        "geopolitical_nation_state_watch" to listOf("Targeting aligns with prior collection priorities. Treat as a sustained campaign, not a one-off.", "Attribution rests on infrastructure overlap; confidence is moderate and may shift as more reporting lands."),
        "incidents_and_breaches" to listOf("Impact is likely limited to the disclosed data set; watch for follow-on phishing against affected users.", "The disclosure is thin on root cause. Expect a fuller account if regulators request one."),
        "law_enforcement_takedowns" to listOf("Expect displacement to other infrastructure within weeks; the takedown reduces capability only briefly.", "Useful source of indicators and victim lists; check whether any monitored sectors appear."),
        "notable_vulnerabilities" to listOf("Exploitation is trivial and public; prioritise internet-facing instances over internal ones.", "No confirmed in-the-wild use yet, but weaponised code is circulating. Patch within the emergency window."),
        "ransomware_activity" to listOf("Victim selection looks opportunistic. Exposed remote access is the common thread.", "The group's leak-site cadence suggests an active affiliate pool; expect more claims this month."),
        "third_party_supply_chain_risk" to listOf("Blast radius depends on how quickly the poisoned version was pulled; check lockfiles and build logs.", "Dependency pinning would have limited exposure here. Review how updates are approved internally."),
    )

private fun <T> Random.pick(list: List<T>): T = list[nextInt(list.size)]

private fun Random.hex(len: Int): String = buildString { repeat(len) { append("0123456789abcdef"[nextInt(16)]) } }

private fun slug(title: String): String = title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(60)

/**
 * 80 deterministic stories (fixed seed): 77 generated, eleven per section, spread over the 30 days before
 * [now], plus the three hand-written incidents behind the seeded push window. The same seed gives the
 * same stories; only `published_ts` moves with the clock. Returned newest first.
 */
internal fun seedStories(
    now: Instant,
    seed: Int = 20261221,
    glances: Map<String, List<String>> = emptyMap(),
): List<FakeStory> {
    val rnd = Random(seed)
    val generated = mutableListOf<FakeStory>()
    var index = 0
    val rounds = TEMPLATES.getValue("general_threat_activity").size
    for (round in 0 until rounds) {
        for ((sectionKey, _) in SECTIONS) {
            val (titleTemplate, glanceTemplate) = TEMPLATES.getValue(sectionKey)[round]
            val actors =
                when (sectionKey) {
                    "ransomware_activity" -> RANSOM_ACTORS
                    "geopolitical_nation_state_watch" -> STATE_ACTORS
                    "general_threat_activity" -> CRIME_ACTORS + STATE_ACTORS.take(3)
                    else -> RANSOM_ACTORS + STATE_ACTORS + CRIME_ACTORS
                }
            val drawnActor = rnd.pick(actors)
            val drawnVp = rnd.pick(VENDOR_PRODUCTS)
            val drawnSector = rnd.pick(SECTORS)
            val actor =
                if (RANSOM_ONLY.any { it in titleTemplate } && drawnActor !in RANSOM_ACTORS) RANSOM_ACTORS[index % RANSOM_ACTORS.size] else drawnActor
            val vp =
                if (APPLIANCE_ONLY.any { it in titleTemplate } && drawnVp.product !in APPLIANCES) {
                    VENDOR_PRODUCTS.filter { it.product in APPLIANCES }.let { it[index % it.size] }
                } else {
                    drawnVp
                }
            val sector = SECTOR_NAMED_BY.firstOrNull { it.first in titleTemplate }?.second ?: drawnSector
            val country = rnd.pick(COUNTRIES)
            val cve = "CVE-2026-${1000 + rnd.nextInt(48000)}"
            val usesActor = "{actor}" in titleTemplate || "{actor}" in glanceTemplate
            val hasActor = usesActor || rnd.nextInt(2) == 0
            val drawnMalware = if (hasActor) actor.malware else rnd.pick(GENERIC_MALWARE)
            val family = MALWARE_NAMED_BY.firstOrNull { it.first in titleTemplate }?.second
            val malware =
                if (family == null || (hasActor && drawnMalware in family)) drawnMalware else family[index % family.size]
            val tool = actor.tools.first()
            val victims = (6 + rnd.nextInt(30)).toString()
            val fill = { t: String ->
                t.replace("{actor}", actor.name).replace("{malware}", malware).replace("{tool}", tool)
                    .replace("{vendor}", vp.vendor).replace("{product}", vp.product).replace("{sector}", sector)
                    .replace("{country}", country).replace("{cve}", cve).replace("{n}", victims)
            }
            val title = fill(titleTemplate)
            // Only the line changes: what the story is about is still decided by the templates, above and below.
            val glance = glances[sectionKey]?.get(round) ?: fill(glanceTemplate)
            val mentionsProduct = "{product}" in titleTemplate
            val isRansomware = sectionKey == "ransomware_activity" || (drawnActor in RANSOM_ACTORS && hasActor && rnd.nextInt(3) == 0)
            val withCve = sectionKey == "notable_vulnerabilities" || (mentionsProduct && rnd.nextInt(2) == 0)
            val source = rnd.pick(SOURCES)
            val ageMinutes = index.toLong() * (30 * 24 * 60) / 77 + rnd.nextInt(180) + 45
            val tail = SUMMARY_TAIL.getValue(sectionKey)[round % 2]
            generated +=
                FakeStory(
                    key = "source_campaign_shadow:srcdoc_${source}_${rnd.hex(24)}",
                    title = title,
                    summary = tail,
                    source = source,
                    sourceUrl = "https://example.com/news/${slug(title)}",
                    tlp = rnd.pick(listOf("Clear", "Clear", "Green", "Amber")),
                    confidence = rnd.pick(listOf("High", "Medium", "Medium", "Low")),
                    isRansomware = isRansomware,
                    sectionKey = sectionKey,
                    actorNames = if (hasActor) listOf(actor.name) else emptyList(),
                    // Only a story that has an actor or names its malware carries one.
                    malware = if (hasActor || "{malware}" in titleTemplate + glanceTemplate) listOf(malware) else emptyList(),
                    tools = if (hasActor) actor.tools.take(1 + rnd.nextInt(2)) else emptyList(),
                    techniques = if (hasActor) actor.techniques.take(2 + rnd.nextInt(2)) else listOf(rnd.pick(listOf("T1566", "T1190", "T1204"))),
                    cves = if (withCve) listOf(cve) else emptyList(),
                    vendors = if ("{vendor}" in titleTemplate || mentionsProduct || withCve) listOf(vp.vendor) else emptyList(),
                    products = if (mentionsProduct || withCve) listOf(vp.product) else emptyList(),
                    targetSectors = listOf(sector),
                    targetCountries = if (rnd.nextInt(3) == 0) listOf(country, rnd.pick(COUNTRIES)).distinct() else listOf(country),
                    publishedAt = now.minus(Duration.ofMinutes(ageMinutes)).minusSeconds(rnd.nextInt(60).toLong()),
                    analystObservation = OBSERVATION.getValue(sectionKey)[round % 2],
                    atAGlance = glance,
                    howTheAttackWorks = HOW_IT_WORKS.getValue(sectionKey)[round % 2],
                    readTimeMinutes = 2 + rnd.nextInt(6),
                )
            index++
        }
    }
    return (generated + windowStories(windowEnd(now), rnd))
        .sortedWith(compareByDescending<FakeStory> { it.publishedAt }.thenBy { it.key })
}

/** How often the server publishes while it is in use. */
internal val PUBLISH_EVERY: Duration = Duration.ofSeconds(45)

/**
 * The stories the server publishes while the app is in use, in the order they appear: one section after another.
 * They are the seed's own templates drawn a second time, each with a second summary line, less every headline the seed
 * already has. Their publish times are set when they go out.
 */
internal fun storiesToPublish(seeded: List<FakeStory>): List<FakeStory> {
    val taken = seeded.mapTo(HashSet()) { it.title }
    return seedStories(Instant.EPOCH, seed = 45, glances = PUBLISHED_GLANCE).filter { taken.add(it.title) }
}

/** The seeded push window ends three hours before the clock's "now"; its three stories sit inside it. */
internal fun windowEnd(now: Instant): Instant = now.minus(Duration.ofHours(3)).minusSeconds(now.epochSecond % 60)

internal fun windowStart(now: Instant): Instant = windowEnd(now).minus(Duration.ofMinutes(20))

private fun windowStories(end: Instant, rnd: Random): List<FakeStory> {
    fun incident(
        title: String,
        glance: String,
        summary: String,
        howItWorks: String,
        minutesBeforeEnd: Long,
        actor: ActorProfile?,
    ) = FakeStory(
        key = "source_campaign_shadow:srcdoc_rss_feed_${rnd.hex(24)}",
        title = title,
        summary = summary,
        source = "rss_feed",
        sourceUrl = "https://example.com/news/${slug(title)}",
        tlp = "Clear",
        confidence = "High",
        isRansomware = actor != null,
        sectionKey = "incidents_and_breaches",
        actorNames = listOfNotNull(actor?.name),
        malware = listOfNotNull(actor?.malware),
        tools = actor?.tools.orEmpty(),
        techniques = actor?.techniques.orEmpty(),
        cves = emptyList(),
        vendors = emptyList(),
        products = emptyList(),
        targetSectors = listOf("Healthcare"),
        targetCountries = listOf("India"),
        publishedAt = end.minus(Duration.ofMinutes(minutesBeforeEnd)),
        analystObservation = "Healthcare victims keep surfacing on leak sites; expect the sector's exposure to grow before it shrinks.",
        atAGlance = glance,
        howTheAttackWorks = howItWorks,
        readTimeMinutes = 3,
    )
    return listOf(
        incident(
            "Ransomware group claims breach of regional hospital network",
            "A ransomware group listed the network on its leak site and published sample patient records.",
            "The group posted the victim on its leak site and released sample records. The hospital network said some clinical systems were offline while it investigates.",
            "Initial access through an exposed VPN appliance, then credential theft, lateral movement to file servers and encryption.",
            3, RANSOM_ACTORS.first(),
        ),
        incident(
            "Hospital chain confirms outage after unauthorised network access",
            "Clinicians moved to paper records while the operator isolated affected systems.",
            "The chain said it detected suspicious activity on its network and took systems offline as a precaution. Appointments were rescheduled and emergency care continued.",
            "The intruder used a stolen administrator credential against a remote-access gateway lacking multi-factor authentication.",
            9, null,
        ),
        incident(
            "Pharmaceutical distributor discloses data theft after extortion demand",
            "Attackers contacted the company with samples of stolen order and supplier records.",
            "The distributor disclosed that an unauthorised party copied commercial files and threatened to publish them. Customers and regulators were notified.",
            "Attackers abused a vulnerable file-transfer server to stage and exfiltrate archives before sending an extortion note.",
            15, null,
        ),
    )
}
