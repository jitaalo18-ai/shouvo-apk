package com.removevocal.app;
import android.test.ActivityInstrumentationTestCase2;
public class SmokeTest extends ActivityInstrumentationTestCase2<MainActivity> {
 public SmokeTest(){super(MainActivity.class);}
 public void testInitialState(){MainActivity a=getActivity();assertTrue(a.pick.isEnabled());assertFalse(a.extract.isEnabled());assertFalse(a.save.isEnabled());assertFalse(a.play.isEnabled());}
 public void testInvalidInput() throws Exception {MainActivity a=getActivity();try{a.convert(android.net.Uri.parse("file:///nonexistent-video.mp4"));fail("Expected failure");}catch(java.io.IOException expected){}}
}