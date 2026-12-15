package kr.smsm.goyo;

import java.io.IOException;

/** The only setting the app can change. All shell commands are constants. */
final class Shutter {
    static final String KEY="csc_pref_camera_forced_shuttersound_key";
    static final String ABSENT="null";
    enum Command {
        READ("settings --user current get system "+KEY),
        MUTE("settings --user current put system "+KEY+" 0"),
        AUDIBLE("settings --user current put system "+KEY+" 1"),
        REMOVE("settings --user current delete system "+KEY);
        final String line;
        Command(String line){this.line=line;}
    }
    interface Device {String run(Command c) throws Exception;}
    interface History {
        String original();
        void backup(String value) throws Exception;
        void finish(String value,boolean clearOriginal) throws Exception;
    }
    interface Progress {void step(int percent,String text);}
    static class Problem extends IOException {
        Problem(String text){super(text);}
    }
    static String check(String raw) throws Problem {
        String v=raw.trim();
        if("0".equals(v)||"1".equals(v)||ABSENT.equals(v)) return v;
        throw new Problem("촬영음 설정값을 읽을 수 없습니다. 기기와 소프트웨어 버전을 확인해 주세요.");
    }
    static String apply(Device device,History history,Progress progress,boolean restore) throws Exception {
        progress.step(62,"현재 설정 확인 중");
        String current=check(device.run(Command.READ));
        String original=history.original();
        String target="0";
        if(restore) {
            if(!"1".equals(original)&&!ABSENT.equals(original)) throw new Problem("이 앱에서 저장한 원래 설정이 없습니다.");
            target=original;
            if(!"0".equals(current) && !target.equals(current))
                throw new Problem("다른 곳에서 설정이 변경되어 복원을 멈췄습니다. 현재 값을 유지했습니다.");
        } else if(!"0".equals(current)) {
            progress.step(72,"기존 설정 저장 중");
            history.backup(current);
        }
        if(!target.equals(current)) {
            progress.step(82,restore?"원래 설정 복원 중":"촬영음 설정 변경 중");
            device.run(restore?(ABSENT.equals(target)?Command.REMOVE:Command.AUDIBLE):Command.MUTE);
        }
        progress.step(94,"변경 결과 확인 중");
        if(!check(device.run(Command.READ)).equals(target))
            throw new Problem("설정값이 유지되지 않았습니다. 기기 정책이나 업데이트에 따라 적용이 제한될 수 있습니다.");
        history.finish(target,restore);
        if(restore) return "원래 설정을 복원했습니다.";
        return current.equals("0")?"이미 무음 설정값이 적용되어 있습니다.":"무음 설정값을 확인했습니다.";
    }
}
