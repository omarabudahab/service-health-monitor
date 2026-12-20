package monitor;

public interface Notifier {

    void opened(Incident incident);

    void closed(Incident incident);
}
