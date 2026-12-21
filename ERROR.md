## Exception

- User Action: ui error
- Request: ACRA report
- Content Country: RU
- Content Language: ru-RU
- App Language: ru_RU
- Service: none
- Endpoint: visionos
- Version: 5.7.0
- OS: Linux Android 11 - 30

<details><summary><b>Crash log </b></summary><p>

`
java.lang.NullPointerException: Attempt to invoke virtual method 'java.lang.Class java.lang.Object.getClass()' on a null object reference
at org.schabi.newpipe.util.utils.getTranslatedKioskName(r8-map-id-0584365fd47838851e93944c30e02993f869a5b876384d904e94c58971c94342:1)
at org.schabi.newpipe.settings.tabs.Tab$FeedTab.getTabName(r8-map-id-0584365fd47838851e93944c30e02993f869a5b876384d904e94c58971c94342:26)
 at org.schabi.newpipe.fragments.MainFragment.updateTitleForTab(r8-map-id-0584365fd47838851e93944c30e02993f869a5b876384d904e94c58971c94342:13)
 at org.schabi.newpipe.fragments.MainFragment.onTabSelected(r8-map-id-0584365fd47838851e93944c30e02993f869a5b876384d904e94c58971c94342:6)
 at com.google.android.material.tabs.TabLayout.selectTab(r8-map-id-0584365fd47838851e93944c30e02993f869a5b876384d904e94c58971c94342:119)
 at com.google.android.material.tabs.TabLayout.populateFromPagerAdapter(r8-map-id-0584365fd47838851e93944c30e02993f869a5b876384d904e94c58971c94342:68)
 at com.google.android.material.tabs.TabLayout.setPagerAdapter(r8-map-id-0584365fd47838851e93944c30e02993f869a5b876384d904e94c58971c94342:39)
 at androidx.viewpager.widget.ViewPager.setAdapter(r8-map-id-0584365fd47838851e93944c30e02993f869a5b876384d904e94c58971c94342:201)
 at org.schabi.newpipe.fragments.MainFragment.setupTabs(r8-map-id-0584365fd47838851e93944c30e02993f869a5b876384d904e94c58971c94342:103)
 at org.schabi.newpipe.fragments.MainFragment.initViews(r8-map-id-0584365fd47838851e93944c30e02993f869a5b876384d904e94c58971c94342:80)
 at org.schabi.newpipe.BaseFragment.onViewCreated(r8-map-id-0584365fd47838851e93944c30e02993f869a5b876384d904e94c58971c94342:1)
 at androidx.fragment.app.Fragment.performViewCreated(r8-map-id-0584365fd47838851e93944c30e02993f869a5b876384d904e94c58971c94342:15)
 at androidx.fragment.app.FragmentStateManager.createView(r8-map-id-0584365fd47838851e93944c30e02993f869a5b876384d904e94c58971c94342:263)
 at androidx.fragment.app.FragmentStateManager.moveToExpectedState(r8-map-id-0584365fd47838851e93944c30e02993f869a5b876384d904e94c58971c94342:198)
 at androidx.fragment.app.FragmentManager.executeOpsTogether(r8-map-id-0584365fd47838851e93944c30e02993f869a5b876384d904e94c58971c94342:1095)
 at androidx.fragment.app.FragmentManager.removeRedundantOperationsAndExecute(r8-map-id-0584365fd47838851e93944c30e02993f869a5b876384d904e94c58971c94342:82)
 at androidx.fragment.app.FragmentManager.execPendingActions(r8-map-id-0584365fd47838851e93944c30e02993f869a5b876384d904e94c58971c94342:170)
 at androidx.fragment.app.FragmentManager.dispatchStateChange(r8-map-id-0584365fd47838851e93944c30e02993f869a5b876384d904e94c58971c94342:65)
 at androidx.fragment.app.FragmentActivity.onStart(r8-map-id-0584365fd47838851e93944c30e02993f869a5b876384d904e94c58971c94342:34)
 at androidx.appcompat.app.AppCompatActivity.onStart(r8-map-id-0584365fd47838851e93944c30e02993f869a5b876384d904e94c58971c94342:1)
 at android.app.Instrumentation.callActivityOnStart(Instrumentation.java:1438)
 at android.app.Activity.performStart(Activity.java:8168)
 at android.app.ActivityThread.handleStartActivity(ActivityThread.java:3625)
 at android.app.servertransaction.TransactionExecutor.performLifecycleSequence(TransactionExecutor.java:221)
 at android.app.servertransaction.TransactionExecutor.cycleToPath(TransactionExecutor.java:201)
 at android.app.servertransaction.TransactionExecutor.executeLifecycleState(TransactionExecutor.java:173)
 at android.app.servertransaction.TransactionExecutor.execute(TransactionExecutor.java:97)
 at android.app.ActivityThread$H.handleMessage(ActivityThread.java:2172)
at android.os.Handler.dispatchMessage(Handler.java:106)
at android.os.Looper.loop(Looper.java:237)
at android.app.ActivityThread.main(ActivityThread.java:8163)
at java.lang.reflect.Method.invoke(Native Method)
at com.android.internal.os.RuntimeInit$MethodAndArgsCaller.run(RuntimeInit.java:656)
at com.android.internal.os.ZygoteInit.main(ZygoteInit.java:967)

`
</details>
<hr>
