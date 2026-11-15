package fixture;
public class SystemInfoBase {
    public int errorCode=0;
    public String errorMessage="original";
    private final Object internal=new Object();
    public Object internal(){return internal;}
}
