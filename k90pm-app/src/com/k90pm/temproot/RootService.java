package com.k90pm.temproot;

import android.os.RemoteException;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

public class RootService extends IRootService.Stub {
    private static final String DT = "/data/local/tmp";

    @Override
    public String exec(String cmd) throws RemoteException {
        try {
            ProcessBuilder pb = new ProcessBuilder("/system/bin/sh", "-c", cmd);
            pb.redirectErrorStream(true);
            Process p = pb.start();
            try {
                p.getOutputStream().close();
            } catch (Throwable ignored) {
            }
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            InputStream in = p.getInputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            in.close();
            p.waitFor();
            return bos.toString("UTF-8");
        } catch (Throwable t) {
            return "ERROR: " + t;
        }
    }

    @Override
    public String stageTimer(byte[] data) throws RemoteException {
        File tmp = new File(DT, "timer2.tmp");
        File dst = new File(DT, "timer2");
        try {
            FileOutputStream fos = new FileOutputStream(tmp);
            fos.write(data);
            fos.getFD().sync();
            fos.close();
            if (dst.exists() && !dst.delete()) {
                return "ERROR: cannot replace " + dst;
            }
            if (!tmp.renameTo(dst)) {
                return "ERROR: cannot rename " + tmp;
            }
            Process ch = new ProcessBuilder("/system/bin/chmod", "755", dst.getAbsolutePath())
                    .redirectErrorStream(true).start();
            ch.waitFor();
            return "staged:" + dst.length();
        } catch (Throwable t) {
            return "ERROR: " + t;
        }
    }

    @Override
    public void startExploit() throws RemoteException {
        try {
            String cmd = "cd " + DT
                    + " && rm -f t.log launch.log"
                    + " && (setsid taskset f ./timer2 fake > t.log 2>&1 </dev/null &)"
                    + " ; echo LAUNCHED";
            ProcessBuilder pb = new ProcessBuilder("/system/bin/sh", "-c", cmd);
            pb.redirectErrorStream(true);
            pb.redirectInput(new File("/dev/null"));
            pb.redirectOutput(new File(DT, "launch.log"));
            pb.start();
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void destroy() {
    }
}
