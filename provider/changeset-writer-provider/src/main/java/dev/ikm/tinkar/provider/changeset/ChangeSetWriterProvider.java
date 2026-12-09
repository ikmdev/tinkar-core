package dev.ikm.tinkar.provider.changeset;

import org.eclipse.collections.api.list.primitive.ImmutableLongList;

import dev.ikm.tinkar.common.alert.AlertObject;
import dev.ikm.tinkar.common.alert.AlertStreams;
import dev.ikm.tinkar.common.id.PublicId;
import dev.ikm.tinkar.common.service.DataActivity;
import dev.ikm.tinkar.common.service.PrimitiveData;
import dev.ikm.tinkar.common.service.SaveState;
import dev.ikm.tinkar.common.service.ServiceKeys;
import dev.ikm.tinkar.common.service.ServiceProperties;
import dev.ikm.tinkar.common.service.TinkExecutor;
import dev.ikm.tinkar.common.util.time.DateTimeUtil;
import dev.ikm.tinkar.entity.ChangeSetWriterService;
import dev.ikm.tinkar.entity.ConceptEntity;
import dev.ikm.tinkar.entity.Entity;
import dev.ikm.tinkar.entity.EntityHandle;
import dev.ikm.tinkar.entity.EntityText;
import dev.ikm.tinkar.entity.EntityVersion;
import dev.ikm.tinkar.entity.PatternEntity;
import dev.ikm.tinkar.entity.SemanticEntity;
import dev.ikm.tinkar.entity.StampEntity;
import dev.ikm.tinkar.entity.boundary.EntityBoundaries;
import dev.ikm.tinkar.entity.boundary.ModuleResidence;
import dev.ikm.tinkar.entity.boundary.Residence;
import dev.ikm.tinkar.entity.boundary.Reach;
import dev.ikm.tinkar.entity.changeset.ChangeSetCompaction;
import dev.ikm.tinkar.entity.changeset.IdentityIndex;
import dev.ikm.tinkar.entity.export.ExportEntitiesToProtobufFile;
import dev.ikm.tinkar.entity.transform.EntityToTinkarSchemaTransformer;
import dev.ikm.tinkar.schema.TinkarMsg;
import dev.ikm.tinkar.terms.KernelConcept;
import org.eclipse.collections.api.list.primitive.ImmutableIntList;
import org.eclipse.collections.api.multimap.MutableMultimap;
import org.eclipse.collections.impl.factory.Multimaps;
import org.eclipse.collections.impl.list.mutable.primitive.LongArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * The ChangeSetWriterProvider class is responsible for writing and managing entity change sets.
 * It provides functionalities to persist entity changes, manage service lifecycles, and ensure
 * proper handling of change set files using zip compression and metadata generation. The class
 * is designed to handle entities efficiently through a service thread, leveraging internal queues
 * for processing and persistence.
 *
 * <h2>A folder per reach (IKE-Network/ike-issues#1313)</h2>
 *
 * Each entity goes to the stream of the residence of the module its latest version is written under,
 * read through {@link ModuleResidence} (design {@code design-2026-11-22-knowledge-shared-local}; reaches
 * since 2026-12-07): ubiquitous data to {@code changeSets/src/main/resources} under the store root, as
 * before, the folder a
 * release packages and Komet's sync adds to git; shared data to {@code sharedChangeSets}, synced
 * on a branch of its own in the knowledge base's remote; local data to {@code localChangeSets}, never synced; local data saved in
 * a file to {@code fileChangeSets}, which no store loads on opening, since the file is its record.
 * The folders of 2026-10-20, {@code instanceChangeSets} and {@code ephemeralChangeSets}, are no
 * longer written, and are still read and cleaned as the local and file folders are. A shared,
 * local or file stream is one file per module per session, named
 * {@code <module name> [<module public id>] <user> <time> <random> ike-cs.zip}, so a module's
 * files can be found, replayed or deleted together. A STAMP goes with the entities written under
 * it, so each file's journal keeps its ordering contract. Until a store holds a module parent,
 * every module is ubiquitous and everything goes to the ubiquitous stream, as it always has.
 *
 * <h2>A change set that cannot be written</h2>
 *
 * A record leaves the queue for good when the file that holds it is closed. When a file cannot be
 * made, written or finished, as with a folder that is not writable or a disk that is full, what it
 * was to hold is queued again, and the writer waits for the next {@link #save()}, which tries once
 * more and fails when it cannot write it either. What is queued as the store closes, and still
 * cannot be written, is in the store and in no change set.
 */
public class ChangeSetWriterProvider implements ChangeSetWriterService, SaveState {
    private static final Logger LOG = LoggerFactory.getLogger(ChangeSetWriterProvider.class);
    private static final long INACTIVITY_THRESHOLD_MILLIS = TimeUnit.MINUTES.toMillis(5);
    /** The suffix of a session's journal while it is being written; the sync layer matches only the finished name. */
    static final String SPOOL_SUFFIX = ".spool";
    /** The folder under the store root shared change sets are written to, synced on a branch of its own in the knowledge base's remote. */
    public static final String SHARED_FOLDER = "sharedChangeSets";
    /** The folder under the store root local change sets are written to, never synced. */
    public static final String LOCAL_FOLDER = "localChangeSets";
    /** The folder under the store root change sets of local data saved in a file are written to, never loaded on opening. */
    public static final String FILE_FOLDER = "fileChangeSets";
    /** The folder local change sets were written to before 2026-11-22, when local data was called instance data: read, no longer written. */
    public static final String INSTANCE_FOLDER = "instanceChangeSets";
    /** The folder file change sets were written to before 2026-11-22, when such data was called ephemeral: read, no longer written. */
    public static final String EPHEMERAL_FOLDER = "ephemeralChangeSets";

    /**
     * Where an entity is written: the ubiquitous stream, or one module's shared, local or file stream.
     *
     * @param residence the residence of the entity's module
     * @param moduleNid the module, for a shared, local or file stream; {@code 0} for ubiquitous data
     */
    record Stream(Residence residence, long moduleNid) {
        static final Stream UBIQUITOUS = new Stream(Residence.UBIQUITOUS, 0);

        /** @return whether the stream holds ubiquitous data, written to the knowledge base's own change sets */
        boolean ubiquitous() {
            return residence.reach() == Reach.UBIQUITOUS;
        }

        /** The stream of a module's data. */
        static Stream of(long moduleNid) {
            Residence residence = ModuleResidence.resolve(moduleNid).residence();
            return residence.reach() == Reach.UBIQUITOUS ? UBIQUITOUS : new Stream(residence, moduleNid);
        }
    }

    /**
     * Represents the various states of the ChangeSetWriterProvider during its lifecycle.
     * <p>     * The STATE enum defines the operational phases for tracking the current status
     * of the service. Each state corresponds to a specific stage or condition
     * during the execution of writing and processing changes.
     * <p>     * The states are:
     * <p>     * <p> - INITIALIZING: The service is starting up and performing initialization tasks.
     * <p> - RUNNING: The service is actively processing and writing entity changes.
     * <p> - ROTATING: The service is in the process of rotating or transitioning its resources,
     *             such as creating a new change set file.
     * <p> - STOPPED: The service has been intentionally stopped and is no longer processing.
     * <p> - FAILED: The service encountered an error or failure preventing it from continuing operation.
     */
    private enum STATE {
        INITIALIZING,
        RUNNING,
        ROTATING,
        STOPPED,
        FAILED
    }

    final AtomicReference<Thread> serviceThread = new AtomicReference<>();
    private final Map<Thread, Semaphore> threadSemaphoreMap = new ConcurrentHashMap<>();
    private final Map<Thread, STATE> threadStateMap = new ConcurrentHashMap<>();
    // One checkpoint at a time: two that overlapped each started a service thread, and the one
    // not kept as serviceThread ran on with a file no checkpoint would close.
    private final Object checkpointLock = new Object();

    /**
     * Initialization-on-demand holder idiom:
     * This is the preferred approach in most cases as it provides lazy initialization with thread safety.
     */
    private static class ChangeSetWriterHolder {
        public static final ChangeSetWriterProvider INSTANCE = new ChangeSetWriterProvider();
    }

    public static ChangeSetWriterProvider provider() {
        return ChangeSetWriterHolder.INSTANCE;
    }

    private final File changeSetFolder;
    /** Where shared change sets go, one stream per module: beside the knowledge folder, and synced as it is. */
    private final File sharedChangeSetFolder;
    /** Where local change sets go, one stream per module: beside the knowledge folder, never packaged or synced with it. */
    private final File localChangeSetFolder;
    /** Where change sets of local data saved in a file go, one stream per module. */
    private final File fileChangeSetFolder;
    /** The folders of 2026-10-20, still cleaned when components are removed. */
    private final File instanceChangeSetFolder;
    private final File ephemeralChangeSetFolder;
    // What cannot be written goes back to its head.
    private final LinkedBlockingDeque<Entity<EntityVersion>> entitiesToWrite = new LinkedBlockingDeque<>();
    /** Why a session's change sets could not be written, until its checkpoint takes it. */
    private final Map<Thread, RuntimeException> threadFailureMap = new ConcurrentHashMap<>();

    private ChangeSetWriterProvider() {
        Optional<File> optionalDataStoreRoot = ServiceProperties.get(ServiceKeys.DATA_STORE_ROOT);
        if (optionalDataStoreRoot.isPresent()) {
            // TODO: Use Paths and Files classes to simplify code and handle file creation errors
            this.changeSetFolder = optionalDataStoreRoot.get().toPath().resolve("changeSets", "src", "main", "resources").toFile();
            this.sharedChangeSetFolder = optionalDataStoreRoot.get().toPath().resolve(SHARED_FOLDER).toFile();
            this.localChangeSetFolder = optionalDataStoreRoot.get().toPath().resolve(LOCAL_FOLDER).toFile();
            this.fileChangeSetFolder = optionalDataStoreRoot.get().toPath().resolve(FILE_FOLDER).toFile();
            this.instanceChangeSetFolder = optionalDataStoreRoot.get().toPath().resolve(INSTANCE_FOLDER).toFile();
            this.ephemeralChangeSetFolder = optionalDataStoreRoot.get().toPath().resolve(EPHEMERAL_FOLDER).toFile();
            if (!changeSetFolder.exists()) {
                changeSetFolder.mkdirs();
            }
            PrimitiveData.getStatesToSave().add(this);
            startService();
        } else {
            throw new IllegalStateException("ServiceKeys.DATA_STORE_ROOT not provided.");
        }
    }

    /**
     * Writes an entity to the change set based on the specified activity.
     * <p>     * Depending on the provided activity, the method will determine whether the
     * entity should be queued for writing or ignored. Specifically, entities with
     * the activity {@code SYNCHRONIZABLE_EDIT} are added to the internal queue for
     * processing. All other activity types do not trigger any action.
     *
     * @param entity the entity to be written or processed based on the activity
     * @param activity the type of data activity that determines the operation
     *                 on the entity; supported activities include SYNCHRONIZABLE_EDIT,
     *                 LOADING_CHANGE_SET, LOADING_UNDERIVED_CHANGE_SET, INITIALIZE, LOCAL_EDIT, and DATA_REPAIR
     * @throws RuntimeException if the thread is interrupted during the operation
     */
    @Override
    public void writeToChangeSet(Entity entity, DataActivity activity) {
        try {
            switch (activity) {
                case SYNCHRONIZABLE_EDIT -> {
                    this.entitiesToWrite.put(entity);
                    LOG.trace("ChangeSetWriterProvider queued entity for changeset write: {}", entity);
                }
                case LOADING_CHANGE_SET, LOADING_UNDERIVED_CHANGE_SET, INITIALIZE, LOCAL_EDIT, DATA_REPAIR -> {
                }
            }
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Closes out a session's journal. Nothing written: the spool goes. Otherwise the spool is
     * compacted into the change set in format 3, one record per component with references by
     * sequence; should the compaction fail, the spool is kept under the change set's name in
     * its format-2 layout, which every reader still accepts.
     *
     * @throws IOException when the records are in no change set
     */
    static void finishSpool(File spool, File changeSet, long entityCount) throws IOException {
        if (entityCount == 0) {
            if (spool.exists() && !spool.delete()) {
                LOG.warn("Could not delete the empty change set spool {}", spool);
            }
            return;
        }
        if (!spool.exists()) {
            throw new NoSuchFileException(spool.getPath(), null, "the journal of a change set is gone");
        }
        try {
            ChangeSetCompaction.Result result = new ChangeSetCompaction(spool, changeSet).call();
            LOG.debug("Compacted change set {}: {}", changeSet.getName(), result.text());
            Files.delete(spool.toPath());
        } catch (Exception e) {
            LOG.error("Could not compact {} into format 3; keeping its format-2 journal as {}", spool.getName(), changeSet.getName(), e);
            try {
                Files.deleteIfExists(changeSet.toPath());
                Files.move(spool.toPath(), changeSet.toPath());
            } catch (IOException moveFailure) {
                moveFailure.addSuppressed(e);
                throw moveFailure;
            }
        }
    }

    /**
     * Generates a random alphanumeric string of the specified length.
     *
     * @param length the length of the random string to generate
     * @return a randomly generated alphanumeric string of the given length
     */
    public static String generateRandomString(int length) {
        String characters = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
        StringBuilder sb = new StringBuilder(length);
        Random random = new Random();

        for (int i = 0; i < length; i++) {
            int randomIndex = random.nextInt(characters.length());
            sb.append(characters.charAt(randomIndex));
        }

        return sb.toString();
    }

    /**
     * Creates a new ZIP file in the change set folder with a unique name. The file name is generated
     * using the following pattern: [USER description] [current timestamp] [random alphanumeric string] ike-cs.zip.
     * <p>     * The method ensures that the generated file name is unique and based on the current time and
     * additional random characters to prevent name collisions.
     *
     * @return a {@code File} object pointing to the newly created ZIP file in the change set folder
     */
    private File newZipFile() {
        return new File(changeSetFolder,
                KernelConcept.USER.description() + " " +
                        DateTimeUtil.nowWithZoneCompact().replace(':', '\uA789') +
                        " " + generateRandomString(3) + " ike-cs.zip");
    }

    /**
     * The file a session's stream is written to. Ubiquitous data keeps its name and folder; a shared,
     * local or file stream is named for its module, by name for a person and by public id for a
     * program, in the folder of its reach, or the file folder for data saved in a file.
     */
    File newZipFile(Stream stream) {
        if (stream.ubiquitous()) {
            return newZipFile();
        }
        File folder = stream.residence().savedInFile() ? fileChangeSetFolder : switch (stream.residence().reach()) {
            case SHARED -> sharedChangeSetFolder;
            case LOCAL, UBIQUITOUS -> localChangeSetFolder;
        };
        if (!folder.exists() && !folder.mkdirs()) {
            LOG.warn("Could not create the change set folder {}", folder);
        }
        return new File(folder, moduleFileName(stream.moduleNid()) + " " + KernelConcept.USER.description() + " "
                + DateTimeUtil.nowWithZoneCompact().replace(':', '\uA789') + " " + generateRandomString(3) + " ike-cs.zip");
    }

    @Override
    public Optional<File> newChangeSet(long moduleNid) {
        Stream stream = Stream.of(moduleNid);
        if (changeSetFolder == null) {
            return Optional.empty();
        }
        return Optional.of(newZipFile(stream));
    }

    /**
     * A module's part of a file name: its name made safe for a file system, and its public id.
     *
     * @param moduleNid the module
     * @return {@code <name> [<uuid>]}
     */
    static String moduleFileName(long moduleNid) {
        String name;
        String id;
        try {
            name = PrimitiveData.textOptional(moduleNid).orElse("module");
            id = PrimitiveData.publicId(moduleNid).leastUuid().toString();
        } catch (RuntimeException e) {
            name = "module";
            id = Long.toString(moduleNid);
        }
        String safe = (name == null ? "module" : name).replace(':', '\uA789').replaceAll("[/\\\\*?\"<>|\\p{Cntrl}]", "-").strip();
        if (safe.length() > 80) {
            safe = safe.substring(0, 80).strip();
        }
        return (safe.isEmpty() ? "module" : safe) + " [" + id + "]";
    }

    /**
     * The name a finished change set takes: its module's name as the file is closed, since a file can be
     * begun by a record stored before its module has a name, as a module's own STAMP is. A module with no
     * name when the file is closed, such as one removed meanwhile, leaves the file the name it was begun with.
     *
     * @param stream what the file holds
     * @param begun  the file as it was named when it was begun
     * @return the file to finish into, in the same folder
     */
    static File finishedFile(Stream stream, File begun) {
        if (stream.ubiquitous() || !PrimitiveData.running()
                || PrimitiveData.textOptional(stream.moduleNid()).isEmpty()) {
            return begun;
        }
        int afterId = begun.getName().indexOf("] ");
        return afterId < 0 ? begun : new File(begun.getParentFile(), moduleFileName(stream.moduleNid()) + begun.getName().substring(afterId + 1));
    }

    /**
     * The stream an entity goes to: the residence of the module its latest version is written under,
     * a STAMP's own module for a STAMP, so a STAMP and the versions written under it share a file.
     */
    static Stream streamOf(Entity<EntityVersion> entity) {
        long module;
        if (entity instanceof StampEntity<?> stamp) {
            module = stamp.moduleNid();
        } else {
            EntityVersion latest = null;
            for (EntityVersion version : entity.versions()) {
                if (latest == null || version.time() >= latest.time()) {
                    latest = version;
                }
            }
            module = latest == null ? 0 : EntityBoundaries.moduleOf(latest.stampNid());
        }
        return Stream.of(module);
    }

    /**
     * Starts the main service thread responsible for processing and writing entity data changes
     * into a ZIP file format. This method creates and manages a virtual thread, utilizing the
     * Thread API with a specific thread name for identification. The service remains operational
     * until explicitly stopped, processing entities passed to it for handling and writing.
     * <p>     * The method performs the following tasks:
     * <p> - Acquires necessary resources for thread execution.
     * <p> - Processes entities from a queue for writing. Handles both committed and uncommitted entities
     *   separately, ensuring uncommitted entities are managed at the end.
     * <p> - Writes data into a ZIP file located in the change set folder, creating a primary "Entities"
     *   entry and a manifest file for metadata when entities are successfully written.
     * <p> - Monitors and aggregates statistical counts including the number of entities, concepts,
     *   semantics, patterns, stamps, and associated module and author identifiers.
     * <p> - Cleans up resources and deletes the ZIP file if no entities were processed or if the file
     *   is empty.
     * <p> - Ensures thread execution is properly controlled, including handling interruptions and failure
     *   scenarios with appropriate state transitions.
     * <p>     * This method is core to managing and persisting changes in the change set, leveraging thread-safe
     * mechanisms and efficient I/O handling.
     *
     * <h2>On-disk ordering contract</h2>
     *
     * Within a change set ZIP, entries are emitted as a journal where each
     * unit is
     * <pre>
     *     uncommitted-stamp-snapshot(s) → dependent-uncommitted-versions → committed-stamp
     * </pre>
     * The unit terminates either at the commit event (the "on-commit drain"
     * path here) or at a rollover / shutdown flush (in which case there is
     * no committed-stamp tail — just the snapshot and its dependents). This
     * makes the journal narrate the actual lifecycle of each stamp:
     * something was edited uncommitted, several entities referenced it
     * uncommitted, and finally the stamp committed.
     *
     * <p>Importers ({@link dev.ikm.tinkar.entity.load.LoadEntitiesFromProtobufFile})
     * merge by {@link PublicId} and are <strong>order-insensitive</strong> —
     * the contract above is for human readers, diagnostic tools, and any
     * downstream consumer that wants to interpret a change set as a
     * narrative. Loaders must never depend on ordering for correctness.
     */
    private void startService() {
        // Held until the thread has closed its file. The thread is registered before it starts,
        // so a checkpoint that comes at once still finds it and waits for its file.
        Semaphore changeSetWriter = new Semaphore(1);
        changeSetWriter.acquireUninterruptibly();
        Thread thread = Thread.ofVirtual().name("ChangeSetWriterProvider-ServiceThread").unstarted(() -> {
            LOG.trace("Starting ChangeSetWriterProvider on service thread: {}", Thread.currentThread());
            try {
                // One journal per stream, opened when its first entity arrives.
                final Map<Stream, Journal> journals = new LinkedHashMap<>();
                final Consumer<Entity<EntityVersion>> write = entityToWrite -> write(journals, entityToWrite);
                try {
                    try {
                        AtomicLong lastWriteTimeMillis = new AtomicLong(System.currentTimeMillis());
                        // A thread that is no longer the service thread stops, should one be left over.
                        while (serviceThread.get() == Thread.currentThread()
                                && threadStateMap.get(Thread.currentThread()) == STATE.RUNNING) {
                            final Entity<EntityVersion> entityToWrite = this.entitiesToWrite.poll(250, TimeUnit.MILLISECONDS);
                            if (entityToWrite != null) {
                                lastWriteTimeMillis.set(System.currentTimeMillis());
                                write.accept(entityToWrite);
                            }
                            if (System.currentTimeMillis() - lastWriteTimeMillis.get() > INACTIVITY_THRESHOLD_MILLIS) {
                                LOG.info("Rotating ChangeSetWriterProvider, no activity for {} minutes.",
                                        TimeUnit.MILLISECONDS.toMinutes(INACTIVITY_THRESHOLD_MILLIS));
                                TinkExecutor.threadPool().submit(this::rotate);
                                // Once per idle period, not at every poll until the rotation comes.
                                lastWriteTimeMillis.set(System.currentTimeMillis());
                            }
                        }
                    } catch (InterruptedException e) {
                    }
                    // Drain: every entity queued before this checkpoint goes into this session's
                    // files, so that when save() or shutdown() completes, everything written to the
                    // changeset before it is in a closed file. The next thread starts only after
                    // this one has closed its files (see checkpoint).
                    // Taken one at a time, so what follows one that cannot be written stays queued.
                    for (int queued = this.entitiesToWrite.size(); queued > 0; queued--) {
                        write.accept(this.entitiesToWrite.remove());
                    }
                } finally {
                    RuntimeException failure = null;
                    for (Journal journal : journals.values()) {
                        try {
                            journal.close();
                        } catch (RuntimeException e) {
                            if (failure == null) {
                                failure = e;
                            } else {
                                failure.addSuppressed(e);
                            }
                        }
                    }
                    if (failure != null) {
                        throw failure;
                    }
                }
            } catch (RuntimeException e) {
                threadFailureMap.put(Thread.currentThread(), e);
                boolean running = threadStateMap.put(Thread.currentThread(), STATE.FAILED) == STATE.RUNNING;
                // A checkpoint that waits for this thread reports a file it could not write; otherwise no one would.
                if (running || !(e instanceof UncheckedIOException)) {
                    throw e;
                }
            } finally {
                changeSetWriter.release();
                threadStateMap.remove(Thread.currentThread());
            }
        });
        threadSemaphoreMap.put(thread, changeSetWriter);
        threadStateMap.put(thread, STATE.RUNNING);
        serviceThread.set(thread);
        thread.start();
    }

    /**
     * Saves without a caller that waits, so a failure is reported here.
     */
    private void rotate() {
        save().exceptionally(failure -> {
            Throwable cause = failure instanceof CompletionException && failure.getCause() != null ? failure.getCause() : failure;
            AlertStreams.getRoot().dispatch(AlertObject.makeError("Change sets", cause.getMessage(), cause));
            return null;
        });
    }

    /**
     * Writes one entity into the journal of its stream, begun when there is none. An entity whose
     * journal cannot be begun goes back to the head of the queue.
     */
    private void write(Map<Stream, Journal> journals, Entity<EntityVersion> entityToWrite) {
        Journal journal;
        try {
            journal = journals.computeIfAbsent(streamOf(entityToWrite), stream -> new Journal(stream, newZipFile(stream)));
        } catch (UncheckedIOException e) {
            entitiesToWrite.addFirst(entityToWrite);
            throw e;
        }
        journal.write(entityToWrite);
    }

    /**
     * One session's change set for one stream: the spooled journal and everything its manifest
     * counts. Entities arrive one at a time; uncommitted ones are held back by STAMP and written
     * when their STAMP commits or the journal closes, so the file keeps the ordering contract
     * described on {@link #startService()}.
     */
    private final class Journal {
        private final Stream stream;
        private final File zipfile;
        private final File spool;
        private final ZipOutputStream zos;
        private final IdentityIndex.Writer identities;
        private final ZipEntry zipEntry = new ZipEntry("Entities");
        private final MutableMultimap<Long, Entity<EntityVersion>> uncommittedEntitiesByStamp = Multimaps.mutable.set.empty();
        private final LongAdder entityCount = new LongAdder();
        private final LongAdder conceptsCount = new LongAdder();
        private final LongAdder semanticsCount = new LongAdder();
        private final LongAdder patternsCount = new LongAdder();
        private final LongAdder stampsCount = new LongAdder();
        // By nid: a public id is never a hash key.
        private final Set<Long> moduleList = new HashSet<>();
        private final Set<Long> authorList = new HashSet<>();
        private final EntityToTinkarSchemaTransformer entityTransformer = EntityToTinkarSchemaTransformer.getInstance();
        /** Whether the store's trees carry derived vertex identities, so the journal's do. */
        private final boolean vertexIdentityDerived;
        /** Every entity given to this journal, queued again should its change set not be written. */
        private final LongArrayList taken = new LongArrayList();
        /** Why a record could not be written to the spool; then the journal cannot be finished. */
        private IOException writeFailure;

        Journal(Stream stream, File zipfile) {
            this.stream = stream;
            this.zipfile = zipfile;
            // A journal opens on its first entity, while the store runs.
            this.vertexIdentityDerived = PrimitiveData.running() && PrimitiveData.vertexIdentityDerived();
            // The journal is spooled in the format-2 layout as entities arrive, under a name
            // the sync layer does not match, and compacted into the change set at close.
            this.spool = new File(zipfile.getParentFile(), zipfile.getName() + SPOOL_SUFFIX);
            LOG.trace("ChangeSetWriterProvider starting new zip file: {}", zipfile.getAbsolutePath());
            try {
                this.zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(spool)));
                // A component is written at each commit; the index lists it once.
                this.identities = new IdentityIndex.Writer(true);
                zos.putNextEntry(zipEntry);
            } catch (IOException e) {
                throw new UncheckedIOException("The change set " + zipfile.getName() + " could not be begun", e);
            }
        }

        /** Writes one entity into this file, or holds it back while it is uncommitted. */
        void write(Entity<EntityVersion> entityToWrite) {
            taken.add(entityToWrite.nid());
            try {
                writeOrHold(entityToWrite);
            } catch (UncheckedIOException e) {
                writeFailure = e.getCause();
                throw e;
            }
        }

        private void writeOrHold(Entity<EntityVersion> entityToWrite) {
            // Read once: it is read from the store, where the commit may land at any moment. Asked twice, the first
            // answer can be to hold the record back and the second that there is no STAMP to hold it under, and the
            // record was then written nowhere (IKE-Network/ike-issues#1313).
            ImmutableLongList uncommittedStampNids = entityToWrite.uncommittedStampNids();
            if (uncommittedStampNids.notEmpty()) {
                // We will write uncommitted versions at the end of the thread to prevent bloat from uncommitted changes,
                // unless they are committed before the thread stops.
                uncommittedStampNids.forEach(stampNid -> {
                    LOG.trace("ChangeSetWriterProvider caching uncommitted entity for stampNid {}:\n{}", stampNid, entityToWrite);
                    uncommittedEntitiesByStamp.remove(stampNid, entityToWrite);
                    uncommittedEntitiesByStamp.put(stampNid, entityToWrite);
                });
            } else {
                // Ordering contract: when a stamp commits, drain its held-back uncommitted
                // history first (snapshots of the stamp itself, then the dependent concept /
                // semantic / pattern versions), then write the now-committed stamp.
                if (entityToWrite instanceof StampEntity stampEntity
                        && uncommittedEntitiesByStamp.containsKey(stampEntity.nid())) {
                    writeStampSnapshotsThenDependents(
                            uncommittedEntitiesByStamp.removeAll(stampEntity.nid()),
                            entityCount, conceptsCount, semanticsCount, patternsCount,
                            stampsCount, moduleList, authorList, entityTransformer, identities, zos);
                }
                writeEntity(entityCount, entityToWrite, conceptsCount, semanticsCount, patternsCount, stampsCount,
                        moduleList, authorList, entityTransformer, identities, zos);
            }
        }

        /**
         * Flushes what is held back, writes the identity index and the manifest, and turns the
         * spool into the change set, or removes it when nothing was written. When that cannot be
         * done, everything this journal was given is queued again; the spool is left, and no
         * reader takes it for a change set.
         */
        void close() {
            IOException failure = writeFailure;
            try {
                if (failure == null) {
                    finishJournal();
                }
            } catch (UncheckedIOException e) {
                failure = e.getCause();
            } catch (IOException e) {
                failure = e;
            } finally {
                closeQuietly(zos);
                closeQuietly(identities);
                if (failure == null) {
                    try {
                        finishSpool(spool, finishedFile(stream, zipfile), entityCount.sum());
                    } catch (IOException e) {
                        failure = e;
                    }
                }
            }
            if (failure != null) {
                queueAgain();
                throw new UncheckedIOException("The change set " + zipfile.getName() + " could not be written", failure);
            }
        }

        /** Puts everything this journal was given back at the head of the queue, as it is in the store now. */
        private void queueAgain() {
            long[] nids = taken.distinct().toArray();
            for (int i = nids.length - 1; i >= 0; i--) {
                try {
                    EntityHandle.get(nids[i]).entity()
                            .ifPresent(entity -> entitiesToWrite.addFirst((Entity<EntityVersion>) (Entity<?>) entity));
                } catch (RuntimeException e) {
                    LOG.error("Component {} is in no change set, and cannot be read to be queued again", nids[i], e);
                }
            }
        }

        /** Writes what is held back, the identity index and the manifest. */
        private void finishJournal() throws IOException {
            // Rollover / shutdown flush. Group held-back entities by stamp nid so each
            // stamp's snapshot is followed by the dependent uncommitted entities that
            // referenced it — the same per-stamp shape as the on-commit drain. Snapshot the
            // key set before iterating, since removeAll mutates it.
            List<Long> stampNidsSnapshot = new ArrayList<>();
            uncommittedEntitiesByStamp.keySet().forEach(stampNidsSnapshot::add);
            for (Long stampNid : stampNidsSnapshot) {
                writeStampSnapshotsThenDependents(
                        uncommittedEntitiesByStamp.removeAll(stampNid),
                        entityCount, conceptsCount, semanticsCount, patternsCount,
                        stampsCount, moduleList, authorList, entityTransformer, identities, zos);
            }
            zos.closeEntry();
            if (entityCount.sum() > 0) {
                LOG.debug("Data zipEntry size: " + zipEntry.getSize());
                LOG.debug("Data zipEntry compressed size: " + zipEntry.getCompressedSize());
                // So a store whose nids encode the pattern loads this changeset in one pass.
                identities.writeTo(zos);
                final ZipEntry manifestEntry = new ZipEntry("META-INF/MANIFEST.MF");
                zos.putNextEntry(manifestEntry);
                zos.write(generateManifestContent(entityCount, conceptsCount, semanticsCount, patternsCount,
                        stampsCount, moduleList, authorList, vertexIdentityDerived).getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();
            }
            zos.flush();
            zos.finish();
            zos.close();
            identities.close();
        }
    }

    private static void closeQuietly(java.io.Closeable closeable) {
        try {
            closeable.close();
        } catch (IOException | RuntimeException e) {
            LOG.debug("Closing {} after a failed close", closeable, e);
        }
    }

    /**
     * Writes a given entity to a ZIP output stream after transforming it,
     * while incrementing corresponding statistical counters for entity types and
     * collecting module and author public IDs for manifest generation.
     *
     * @param entityCount the counter for the total number of entities processed
     * @param entityToWrite the entity to be written
     * @param conceptsCount the counter for the number of concept entities processed
     * @param semanticsCount the counter for the number of semantic entities processed
     * @param patternsCount the counter for the number of pattern entities processed
     * @param stampsCount the counter for the number of stamp entities processed
     * @param moduleList the set collecting the nids of modules, for manifest generation
     * @param authorList the set collecting the nids of authors, for manifest generation
     * @param entityTransformer the transformer used to convert entities to Tinkar schema messages
     * @param zos the ZIP output stream to write the entity data into
     */
    private static void writeEntity(LongAdder entityCount,
                                    Entity<EntityVersion> entityToWrite,
                                    LongAdder conceptsCount,
                                    LongAdder semanticsCount,
                                    LongAdder patternsCount,
                                    LongAdder stampsCount,
                                    Set<Long> moduleList,
                                    Set<Long> authorList,
                                    EntityToTinkarSchemaTransformer entityTransformer,
                                    IdentityIndex.Writer identities,
                                    ZipOutputStream zos) {
        entityCount.increment();
        switch (entityToWrite) {
            case ConceptEntity _ -> conceptsCount.increment();
            case SemanticEntity _ -> semanticsCount.increment();
            case PatternEntity _ -> patternsCount.increment();
            case StampEntity stampEntity -> {
                stampsCount.increment();
                // Store Module & Author Dependencies for Manifest
                moduleList.add(stampEntity.moduleNid());
                authorList.add(stampEntity.authorNid());
            }
            default -> {
                throw new IllegalStateException("Unexpected value: " + EntityText.diagnostic(entityToWrite));
            }
        }
        // Transform and write data
        try {
            TinkarMsg tinkarMsg = entityTransformer.transform(entityToWrite);
            tinkarMsg.writeDelimitedTo(zos);
            identities.add(tinkarMsg);
            LOG.debug("ChangeSetWriterProvider wrote Entity:\n{}", entityToWrite);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Writes a held-back uncommitted group to the ZIP, partitioned so that
     * {@link StampEntity} snapshots come first and the dependent
     * concept / semantic / pattern entities follow. Used by both the
     * on-commit drain (when a stamp transitions from uncommitted to committed)
     * and the rollover / shutdown flush, so the on-disk ordering contract
     * — <em>uncommitted-snapshot → dependents</em> — is consistent across
     * paths.
     *
     * <p>The underlying multimap value collection is a {@code MutableSet}
     * with no defined iteration order; the partition is what gives the
     * output a stable shape.
     *
     * @param heldBack          the entities to flush; iterated once
     * @param entityCount       counter for total entities written
     * @param conceptsCount     counter for concept entities written
     * @param semanticsCount    counter for semantic entities written
     * @param patternsCount     counter for pattern entities written
     * @param stampsCount       counter for stamp entities written
     * @param moduleList        set collecting the nids of modules, for the manifest
     * @param authorList        set collecting author public IDs for the manifest
     * @param entityTransformer transformer that produces protobuf messages
     * @param identities        the changeset's identity index, told of each record written
     * @param zos               the open ZIP output stream
     */
    private static void writeStampSnapshotsThenDependents(
            Iterable<Entity<EntityVersion>> heldBack,
            LongAdder entityCount,
            LongAdder conceptsCount,
            LongAdder semanticsCount,
            LongAdder patternsCount,
            LongAdder stampsCount,
            Set<Long> moduleList,
            Set<Long> authorList,
            EntityToTinkarSchemaTransformer entityTransformer,
            IdentityIndex.Writer identities,
            ZipOutputStream zos) {
        List<Entity<EntityVersion>> stampSnapshots = new ArrayList<>();
        List<Entity<EntityVersion>> dependents = new ArrayList<>();
        for (Entity<EntityVersion> e : heldBack) {
            if (e instanceof StampEntity) {
                stampSnapshots.add(e);
            } else {
                dependents.add(e);
            }
        }
        for (Entity<EntityVersion> e : stampSnapshots) {
            writeEntity(entityCount, e, conceptsCount, semanticsCount, patternsCount,
                    stampsCount, moduleList, authorList, entityTransformer, identities, zos);
        }
        for (Entity<EntityVersion> e : dependents) {
            writeEntity(entityCount, e, conceptsCount, semanticsCount, patternsCount,
                    stampsCount, moduleList, authorList, entityTransformer, identities, zos);
        }
    }

    /**
     * Generates the content for a manifest file based on the provided entity counts, module data,
     * and author data. This method aggregates the totals and passes them to another utility
     * method that constructs the final manifest content.
     *
     * @param entityCount the counter for the total number of entities processed
     * @param conceptsCount the counter for the total number of concepts processed
     * @param semanticsCount the counter for the total number of semantics processed
     * @param patternsCount the counter for the total number of patterns processed
     * @param stampsCount the counter for the total number of stamps processed
     * @param moduleList the nids of the modules collected for the manifest
     * @param authorList the nids of the authors collected for the manifest
     * @param vertexIdentityDerived whether the store's trees carry derived vertex identities
     * @return the generated manifest content as a String
     */
    private String generateManifestContent(LongAdder entityCount,
                                           LongAdder conceptsCount,
                                           LongAdder semanticsCount,
                                           LongAdder patternsCount,
                                           LongAdder stampsCount,
                                           Set<Long> moduleList,
                                           Set<Long> authorList,
                                           boolean vertexIdentityDerived) {
        return ExportEntitiesToProtobufFile.generateManifestContent(entityCount.sum(),
                conceptsCount.sum(),
                semanticsCount.sum(),
                patternsCount.sum(),
                stampsCount.sum(),
                ExportEntitiesToProtobufFile.publicIds(moduleList),
                ExportEntitiesToProtobufFile.publicIds(authorList),
                vertexIdentityDerived);
    }

    /**
     * Saves the current state of the change set writer by initiating a checkpoint.
     * <p>     * The method performs the following actions:
     * <p> - If a service thread is currently running, it interrupts the thread to ensure
     *   any ongoing processing is stopped, and all changes are written to the open zip file.
     * <p> - If the restart parameter is set to true, it initiates a new service thread
     *   by calling the {@code startService} method, effectively resetting the processing
     *   state. The reset writer will write to a new zip file.
     */
    /**
     * Removes components' records from the shared, local and file change sets, and from the
     * folders of 2026-10-20 (IKE-Network/ike-issues#1313). The session's journals are closed first,
     * so every record queued before is in a finished file; each finished file of those folders is
     * then written again without the components' records, or deleted when nothing is left in it.
     * The knowledge folder is never touched: its change sets are immutable and exchanged.
     */
    @Override
    public dev.ikm.tinkar.common.service.ScopeErasure.ChangeSetRemoval removeComponents(java.util.Set<java.util.UUID> components) {
        dev.ikm.tinkar.common.service.ScopeErasure.ChangeSetRemoval removal = dev.ikm.tinkar.common.service.ScopeErasure.ChangeSetRemoval.NONE;
        if (components.isEmpty()) {
            return removal;
        }
        removal = removeFrom(components, sharedChangeSetFolder, localChangeSetFolder, fileChangeSetFolder,
                instanceChangeSetFolder, ephemeralChangeSetFolder);
        LOG.info("Removed {} record(s) from shared, local and file change sets: {} file(s) rewritten, {} deleted",
                removal.records(), removal.rewritten(), removal.deleted());
        return removal;
    }

    /**
     * Removes knowledge components' records from the knowledge change sets: the one exception to
     * their being immutable (IKE-Network/ike-issues#1313; the fourth question before step 2 of
     * {@code design-2026-11-22-knowledge-shared-local}, settled by KEC on 2026-11-22), for the
     * narrations written before 2026-11-08 as knowledge about documents saved in files, once they
     * are moved into the documents' repositories.
     */
    @Override
    public dev.ikm.tinkar.common.service.ScopeErasure.ChangeSetRemoval removeKnowledgeComponents(java.util.Set<java.util.UUID> components) {
        if (components.isEmpty()) {
            return dev.ikm.tinkar.common.service.ScopeErasure.ChangeSetRemoval.NONE;
        }
        dev.ikm.tinkar.common.service.ScopeErasure.ChangeSetRemoval removal = removeFrom(components, changeSetFolder);
        LOG.info("Removed {} record(s) from knowledge change sets: {} file(s) rewritten, {} deleted",
                removal.records(), removal.rewritten(), removal.deleted());
        return removal;
    }

    /** Closes the journals, then writes each finished change set of the folders again without the components' records. */
    private dev.ikm.tinkar.common.service.ScopeErasure.ChangeSetRemoval removeFrom(java.util.Set<java.util.UUID> components, File... folders) {
        dev.ikm.tinkar.common.service.ScopeErasure.ChangeSetRemoval removal = dev.ikm.tinkar.common.service.ScopeErasure.ChangeSetRemoval.NONE;
        try {
            save().get(5, TimeUnit.MINUTES);
        } catch (InterruptedException | ExecutionException | java.util.concurrent.TimeoutException e) {
            throw new IllegalStateException("Could not close the change-set journals before removing records", e);
        }
        for (File folder : folders) {
            if (folder == null || !folder.isDirectory()) {
                continue;
            }
            File[] changeSets = folder.listFiles((dir, name) -> name.endsWith("ike-cs.zip"));
            if (changeSets == null) {
                continue;
            }
            java.util.Arrays.sort(changeSets);
            for (File changeSet : changeSets) {
                try {
                    dev.ikm.tinkar.entity.changeset.ChangeSetRemoval.Result result =
                            dev.ikm.tinkar.entity.changeset.ChangeSetRemoval.remove(changeSet, components);
                    removal = removal.plus(new dev.ikm.tinkar.common.service.ScopeErasure.ChangeSetRemoval(1,
                            result.rewritten() ? 1 : 0, result.deleted() ? 1 : 0, result.removed()));
                } catch (IOException | RuntimeException e) {
                    throw new IllegalStateException("Could not remove records from " + changeSet.getName(), e);
                }
            }
        }
        return removal;
    }

    /**
     * Closes the open change sets and begins new ones for what is written next.
     *
     * @return completes when everything queued before now is in a closed file, and fails with an
     *         {@link UncheckedIOException} when it cannot be; it then stays queued for the next save
     */
    @Override
    public CompletableFuture<Void> save() {
        if (serviceThread.get() != null) {
            LOG.trace("Rotating ChangeSetWriterProvider on service thread: {}", serviceThread.get());
        }
        return checkpoint(true);
    }

    /**
     * Shuts down the ChangeSetWriterProvider, ensuring any necessary finalization
     * or cleanup steps are completed.
     * <p>     * This method performs the following actions:
     * <p> - Logs the initiation of the shutdown process.
     * <p> - Executes a checkpoint operation to save the current state without restarting the service.
     * <p> - Acquires the maximum allowed writer permits, effectively blocking further writing operations.
     * <p> - Logs the completion of the shutdown process.
     * <p>     * This implementation ensures that all active resources are managed or released properly
     * to facilitate a clean shutdown of the service.
     */
    @Override
    public void shutdown() {
        LOG.info("Start shutdown of ChangeSetWriterProvider");
        try {
            checkpoint(false).get();
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } catch (ExecutionException e) {
            if (!(e.getCause() instanceof UncheckedIOException)) {
                throw new RuntimeException(e);
            }
            // Not thrown: the store is saved after this, and it has what the change sets lack.
            LOG.error("{} record(s) are in the store and in no change set", entitiesToWrite.size(), e.getCause());
        }
        LOG.info("Finish shutdown of ChangeSetWriterProvider");
    }

    /**
     * Manages the checkpoint operation for the ChangeSetWriterProvider service.
     * The method either interrupts the current service thread to prepare for state change
     * or transitions the state of the service based on the {@code restart} parameter.
     *
     * @param restart a flag indicating whether the service should restart after the checkpoint.
     *                If {@code true}, the service state transitions to {@code ROTATING},
     *                and a new service thread is started to continue operations.
     *                If {@code false}, the service state transitions to {@code STOPPED}.
     * @return fails with an {@link UncheckedIOException} when what was queued could not be written
     */
    private CompletableFuture<Void> checkpoint(boolean restart) {
        return CompletableFuture.supplyAsync(() -> {
            synchronized (checkpointLock) {
                STATE state = restart ? STATE.ROTATING : STATE.STOPPED;
                boolean inSession = threadSemaphoreMap.containsKey(serviceThread.get());
                RuntimeException failure = endSession(state);
                // What a session could not write is queued again and tried once more, since what was in the way may
                // be gone by now: the session may have ended long before this checkpoint. A record that itself cannot
                // be written is not queued again, and the rest is.
                if (failure != null || !inSession && !entitiesToWrite.isEmpty()) {
                    do {
                        startService();
                        failure = endSession(state);
                    } while (failure != null && !(failure instanceof UncheckedIOException));
                }
                if (failure != null) {
                    // No new session: it would only fail in turn. The next checkpoint tries again.
                    throw failure;
                }
                if (restart) {
                    // Only now a new thread with a new file, so it takes nothing queued before the checkpoint.
                    startService();
                }
                return null;
            }
        }, TinkExecutor.ioThreadPool());
    }

    /**
     * Ends the session of the service thread, if it has one, and waits for it to drain the queue into its files and
     * close them: everything queued before is then in a closed file, or queued again.
     *
     * @param state the state that ends it
     * @return why its change sets could not be written, or {@code null}
     */
    private RuntimeException endSession(STATE state) {
        Thread thread = serviceThread.get();
        Semaphore changeSetWriter = thread == null ? null : threadSemaphoreMap.remove(thread);
        if (changeSetWriter == null) {
            return null;
        }
        LOG.trace("Stopping ChangeSetWriterProvider on service thread: {}", thread);
        threadStateMap.put(thread, state);
        changeSetWriter.acquireUninterruptibly();
        threadStateMap.remove(thread);
        LOG.trace("Stopped ChangeSetWriterProvider on service thread: {}", thread);
        return threadFailureMap.remove(thread);
    }
}
