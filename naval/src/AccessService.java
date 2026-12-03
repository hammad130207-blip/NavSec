import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;
import java.util.Map;

/** Java RMI interface: other Java clients can call these on port 1099. */
public interface AccessService extends Remote {
    String scan(String uid, String zone) throws RemoteException;
    void motion(String zone) throws RemoteException;
    List<Map<String, String>> logs() throws RemoteException;
    List<Map<String, String>> personnel() throws RemoteException;
}
