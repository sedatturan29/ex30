package com.ex30.track.timing
import java.time.ZonedDateTime
import kotlin.test.*
import kotlin.io.path.createTempDirectory

class PerformanceTest {
    @Test fun interpolatedRunsAndSlope() {
        val p=Performance()
        val events=(0..240).flatMap { i ->
            val t=i/10.0
            val v=if(t<=12) 5*t else 120-5*t
            val d=if(t<=12) 2.5*t*t else 720-2.5*(24-t)*(24-t)
            p.add(i*100000000L,v,d*.02)
        }
        assertEquals(listOf("0–100","100–200","400 m","100–0"),events.map { it.name })
        assertEquals(400.0,events[2].metres,.001)
        assertEquals(100/3.6/5,events[1].seconds,.001)
        events.forEach { assertEquals(2.0,it.grade!!,.001); assertFalse(it.sparse) }
    }
    @Test fun invalidBreaksAndMissingElevation() {
        val p=Performance()
        p.add(0,0.0,null)
        assertTrue(p.add(4000000000,32.0,null).isEmpty())
        p.interrupt()
        p.add(5000000000,0.0,null)
        p.add(6000000000,15.0,null)
        val r=p.add(7000000000,30.0,null).single()
        assertTrue(r.sparse); assertNull(r.grade)
        assertEquals(Signal.SPARSE,signal(0,3f,1.0,28.0))
        assertEquals(Signal.LOST,signal(2501,3f,10.0,28.0))
        assertEquals(Signal.INACCURATE,signal(10,16f,10.0,28.0))
        assertEquals(Signal.READY,signal(10,3f,10.0,28.0))
    }
    @Test fun timedLapsOnBothPresets() {
        for (id in listOf("istanbul","korfez")) {
            val layout=assertNotNull(Circuits.layout(id))
            val g=TrackGeometry(layout)
            val session=DeviceSession(layout=layout)
            for (i in 0..2200) {
                val point=g.projection.toLatLon(g.pointAt((i-10.5)*g.lengthM/1000))
                val time=i*100000000L
                session.accept(com.ex30.track.model.GpsSample(time,null,point.lat,point.lon,
                    speedMps=g.lengthM/100,source=com.ex30.track.model.DataSource.PHONE_GPS),3f,time)
            }
            val lap=session.engine!!.completedLaps.last()
            assertTrue(lap.valid,id)
            assertEquals(100.0,lap.lapNanos/1e9,0.01)
        }
    }

    @Test fun replayAndExpiry() {
        val dir=createTempDirectory().toFile()
        val f=dir.resolve("100_learn_GPS.trk")
        val fr=Frame(0,1.0,1.0,null,null,5f,"5/9","—","—",2,3,null,null,1000000000,true)
        val result=RunResult("400 m",20.1,400.0,null,null,true)
        f.writeText(fr.line()+"\n"+result.line(0)+"\ntruncated")
        val read=TrackArchive.read(f)
        assertEquals(fr,read.frames.single());assertEquals(result,read.runs.single().second)
        assertEquals(1,read.laps.single().first)
        val date=ZonedDateTime.parse("2024-01-31T10:00:00Z")
        f.setLastModified(date.toInstant().toEpochMilli())
        TrackArchive.clean(dir,Retention.NEVER,null,date.plusYears(10));assertTrue(f.exists())
        TrackArchive.clean(dir,Retention.MONTH,null,date.plusDays(28));assertTrue(f.exists())
        TrackArchive.clean(dir,Retention.MONTH,f,date.plusMonths(1));assertTrue(f.exists())
        TrackArchive.clean(dir,Retention.MONTH,null,date.plusMonths(1));assertFalse(f.exists())
        dir.delete()
    }
}
