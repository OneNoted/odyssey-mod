package odyssey.home;

import java.util.Objects;
import odyssey.net.Model.Account;
import odyssey.net.Model.Snapshot;
import odyssey.net.Standing;

public interface Door {
    record Now(Standing standing, Snapshot data, String since, String ended) {
        public Now next(Standing standing, Snapshot data, String since, String ended) {
            return this.standing == standing && this.data == data && Objects.equals(this.since, since) && Objects.equals(this.ended, ended) ? this : new Now(standing, data, since, ended);
        }

        public boolean live() { return standing == Standing.CONNECTED; }
        public boolean known() { return data.access() != null && data.access().admitted(); }
    }

    Now now();

    Account player();

    boolean invited();

    void open();

    void join();
}
