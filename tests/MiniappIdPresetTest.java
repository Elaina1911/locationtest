import dev.pengdeng.locationlab.MiniappIdPreset;
import dev.pengdeng.locationlab.MiniappDeviceIdProxy;
import dev.pengdeng.locationlab.AndroidIdPolicy;
public final class MiniappIdPresetTest {
    public static void main(String[] args) {
        int n=0;
        if(!MiniappDeviceIdProxy.valid(MiniappIdPreset.ID))throw new AssertionError();n++;
        if(AndroidIdPolicy.valid(MiniappIdPreset.ID))throw new AssertionError();n++;
        for(String s:new String[]{null,"","invalid","0".repeat(16)}) {
            if(!MiniappIdPreset.initial(s).equals(MiniappIdPreset.ID))throw new AssertionError();n++;
        }
        String custom="B".repeat(64);
        if(!MiniappIdPreset.initial(custom).equals(custom))throw new AssertionError();n++;
        if(!MiniappIdPreset.initial(MiniappIdPreset.ID).equals(MiniappIdPreset.ID))throw new AssertionError();n++;
        System.out.println("MiniappIdPresetTest: "+n+" checks passed");
    }
}
